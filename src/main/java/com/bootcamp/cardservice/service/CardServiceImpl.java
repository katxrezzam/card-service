package com.bootcamp.cardservice.service;

import com.bootcamp.cardservice.client.CreditClient;
import com.bootcamp.cardservice.client.CustomerClient;
import com.bootcamp.cardservice.dto.CardMapper;
import com.bootcamp.cardservice.dto.CardRequest;
import com.bootcamp.cardservice.dto.CardResponse;
import com.bootcamp.cardservice.dto.CardUpdateRequest;
import com.bootcamp.cardservice.dto.MovementMapper;
import com.bootcamp.cardservice.dto.MovementRequest;
import com.bootcamp.cardservice.dto.MovementResponse;
import com.bootcamp.cardservice.exception.CardNotFoundException;
import com.bootcamp.cardservice.exception.InsufficientCreditException;
import com.bootcamp.cardservice.exception.InvalidBusinessRuleException;
import com.bootcamp.cardservice.model.CreditCard;
import com.bootcamp.cardservice.model.Movement;
import com.bootcamp.cardservice.model.MovementType;
import com.bootcamp.cardservice.repository.CardRepository;
import com.bootcamp.cardservice.repository.MovementRepository;
import java.math.BigDecimal;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Implementacion de {@link CardService}. Mismo rigor que account-service/credit-service:
 * validaciones diferidas con Mono.defer, updates atomicos de Mongo para los cambios de saldo
 * (nunca read-modify-write en Java), idempotencia obligatoria en consumos y pagos.
 *
 * <p>Nota sobre atomicidad de consume(): creditLimit es inmutable una vez que la tarjeta tiene
 * algun movimiento (update() lo bloquea en ese caso - ver mas abajo), asi que leerlo antes del
 * update atomico y usarlo como constante en el filtro es seguro: no puede cambiar por debajo
 * mientras se procesa el consumo.
 */
@Service
public class CardServiceImpl implements CardService {

    private static final Logger log = LoggerFactory.getLogger(CardServiceImpl.class);

    private final CardRepository cardRepository;
    private final MovementRepository movementRepository;
    private final ReactiveMongoTemplate mongoTemplate;
    private final CustomerClient customerClient;
    private final CreditClient creditClient;

    /** Inyecta repositorios, la plantilla Mongo para updates atomicos y los clientes
     * de customer-service y credit-service. */
    public CardServiceImpl(
            CardRepository cardRepository,
            MovementRepository movementRepository,
            ReactiveMongoTemplate mongoTemplate,
            CustomerClient customerClient,
            CreditClient creditClient) {
        this.cardRepository = cardRepository;
        this.movementRepository = movementRepository;
        this.mongoTemplate = mongoTemplate;
        this.customerClient = customerClient;
        this.creditClient = creditClient;
    }

    @Override
    public Mono<CardResponse> create(CardRequest request) {
        return customerClient.getCustomer(request.customerId())
                .then(Mono.defer(() -> validateNoOverdueDebt(request.customerId())))
                .then(Mono.defer(() -> cardRepository.save(CardMapper.toEntity(request))))
                .doOnNext(saved -> log.info(
                        "Tarjeta creada id={} customerId={}", saved.getId(), saved.getCustomerId()))
                .map(CardMapper::toResponse);
    }

    /** Bloquea el alta de una tarjeta si el cliente tiene deuda vencida en cualquier credito
     * (D8, Fase III: "no podra adquirir un producto"). */
    private Mono<Void> validateNoOverdueDebt(String customerId) {
        return creditClient.hasOverdueDebt(customerId)
                .flatMap(overdue -> overdue
                        ? Mono.<Void>error(new InvalidBusinessRuleException(
                                "El cliente tiene una deuda vencida y no puede adquirir "
                                        + "productos nuevos"))
                        : Mono.empty());
    }

    @Override
    public Flux<CardResponse> findAll(String customerId) {
        Flux<CreditCard> cards = customerId == null || customerId.isBlank()
                ? cardRepository.findAll()
                : cardRepository.findByCustomerId(customerId);
        return cards.map(CardMapper::toResponse);
    }

    @Override
    public Mono<Boolean> hasCardForCustomer(String customerId) {
        return cardRepository.findByCustomerId(customerId).hasElements();
    }

    @Override
    public Mono<CardResponse> findById(String id) {
        return findEntityById(id).map(CardMapper::toResponse);
    }

    @Override
    public Mono<CardResponse> update(String id, CardUpdateRequest request) {
        return findEntityById(id)
                .flatMap(existing -> movementRepository.existsByCardId(id)
                        .flatMap(hasMovements -> {
                            if (hasMovements) {
                                return Mono.<CreditCard>error(new InvalidBusinessRuleException(
                                        "No se puede modificar una tarjeta que ya tiene "
                                                + "movimientos"));
                            }
                            existing.setCreditLimit(request.creditLimit());
                            return cardRepository.save(existing);
                        }))
                .doOnNext(saved -> log.info("Tarjeta actualizada id={}", saved.getId()))
                .map(CardMapper::toResponse);
    }

    @Override
    public Mono<Void> delete(String id) {
        return findEntityById(id)
                .flatMap(card -> {
                    boolean hasBalance = card.getUsedAmount() != null
                            && card.getUsedAmount().compareTo(BigDecimal.ZERO) != 0;
                    if (hasBalance) {
                        return Mono.<CreditCard>error(new InvalidBusinessRuleException(
                                "No se puede eliminar una tarjeta con saldo consumido "
                                        + "pendiente de pago"));
                    }
                    return Mono.just(card);
                })
                .flatMap(cardRepository::delete)
                .doOnSuccess(v -> log.info("Tarjeta eliminada id={}", id));
    }

    @Override
    public Flux<MovementResponse> findMovements(
            String cardId, Instant from, Instant to, Integer limit) {
        return findEntityById(cardId)
                .flatMapMany(card -> resolveMovements(cardId, from, to, limit))
                .map(MovementMapper::toResponse);
    }

    private Flux<Movement> resolveMovements(
            String cardId, Instant from, Instant to, Integer limit) {
        if (limit != null) {
            return movementRepository.findByCardIdOrderByTimestampDesc(cardId).take(limit);
        }
        if (from != null || to != null) {
            return movementRepository.findByCardIdAndTimestampBetween(
                    cardId,
                    from != null ? from : Instant.EPOCH,
                    to != null ? to : Instant.now());
        }
        return movementRepository.findByCardId(cardId);
    }

    @Override
    public Mono<MovementResponse> consume(
            String cardId, MovementRequest request, String idempotencyKey) {
        return processMovement(cardId, request, idempotencyKey, MovementType.CONSUMPTION);
    }

    @Override
    public Mono<MovementResponse> pay(
            String cardId, MovementRequest request, String idempotencyKey) {
        return processMovement(cardId, request, idempotencyKey, MovementType.PAYMENT);
    }

    private Mono<Movement> findEntityByIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return Mono.empty();
        }
        return movementRepository.findByIdempotencyKey(idempotencyKey);
    }

    private Mono<MovementResponse> processMovement(
            String cardId, MovementRequest request, String idempotencyKey, MovementType type) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return Mono.error(new InvalidBusinessRuleException(
                    "El header Idempotency-Key es obligatorio en consumos y pagos"));
        }
        return findEntityByIdempotencyKey(idempotencyKey)
                .map(MovementMapper::toResponse)
                .switchIfEmpty(Mono.defer(
                        () -> executeMovement(cardId, request, idempotencyKey, type)));
    }

    private Mono<MovementResponse> executeMovement(
            String cardId, MovementRequest request, String idempotencyKey, MovementType type) {
        return findEntityById(cardId)
                .flatMap(card -> applyMovement(card, request.amount(), type))
                .flatMap(updatedCard -> recordMovement(
                        updatedCard, request.amount(), idempotencyKey, type))
                .doOnNext(movement -> log.info("Movimiento {} registrado cardId={}", type, cardId))
                .map(MovementMapper::toResponse);
    }

    private Mono<CreditCard> findEntityById(String id) {
        return cardRepository.findById(id)
                .switchIfEmpty(Mono.defer(() -> Mono.error(new CardNotFoundException(id))));
    }

    /**
     * Consumo: filtro atomico usedAmount &lt;= (creditLimit - amount), para no superar nunca el
     * limite. Pago: filtro atomico usedAmount &gt;= amount, para no pagar mas de lo adeudado.
     * Ambos casos son comparaciones simples campo-vs-constante, seguras de expresar como
     * Criteria de Mongo sin necesitar $expr.
     */
    private Mono<CreditCard> applyMovement(CreditCard card, BigDecimal amount, MovementType type) {
        Query query = Query.query(Criteria.where("_id").is(card.getId()));
        Update update = new Update().currentDate("updatedAt");

        if (type == MovementType.CONSUMPTION) {
            BigDecimal maxUsedAllowed = card.getCreditLimit().subtract(amount);
            query.addCriteria(Criteria.where("usedAmount").lte(maxUsedAllowed));
            update.inc("usedAmount", amount);
        } else {
            query.addCriteria(Criteria.where("usedAmount").gte(amount));
            update.inc("usedAmount", amount.negate());
        }

        FindAndModifyOptions options = FindAndModifyOptions.options().returnNew(true);
        return mongoTemplate
                .findAndModify(query, update, options, CreditCard.class)
                .switchIfEmpty(Mono.defer(() -> type == MovementType.CONSUMPTION
                        ? Mono.error(new InsufficientCreditException(card.getId()))
                        : Mono.error(new InvalidBusinessRuleException(
                                "No se puede pagar mas de lo adeudado en la tarjeta "
                                        + card.getId()))));
    }

    private Mono<Movement> recordMovement(
            CreditCard card, BigDecimal amount, String idempotencyKey, MovementType type) {
        Movement movement = Movement.builder()
                .cardId(card.getId())
                .type(type)
                .amount(amount)
                .usedAmountAfter(card.getUsedAmount())
                .timestamp(Instant.now())
                .idempotencyKey(idempotencyKey)
                .build();
        return movementRepository.save(movement);
    }
}
