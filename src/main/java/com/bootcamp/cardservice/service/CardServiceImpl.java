package com.bootcamp.cardservice.service;

import com.bootcamp.cardservice.client.AccountClient;
import com.bootcamp.cardservice.client.CreditClient;
import com.bootcamp.cardservice.client.CustomerClient;
import com.bootcamp.cardservice.dto.CardMapper;
import com.bootcamp.cardservice.dto.CardRequest;
import com.bootcamp.cardservice.dto.CardResponse;
import com.bootcamp.cardservice.dto.CardUpdateRequest;
import com.bootcamp.cardservice.dto.MovementMapper;
import com.bootcamp.cardservice.dto.MovementRequest;
import com.bootcamp.cardservice.dto.MovementResponse;
import com.bootcamp.cardservice.event.CardEventPublisher;
import com.bootcamp.cardservice.event.CardEventType;
import com.bootcamp.cardservice.exception.CardNotFoundException;
import com.bootcamp.cardservice.exception.InsufficientCreditException;
import com.bootcamp.cardservice.exception.InvalidBusinessRuleException;
import com.bootcamp.cardservice.model.Card;
import com.bootcamp.cardservice.model.CardType;
import com.bootcamp.cardservice.model.Movement;
import com.bootcamp.cardservice.model.MovementCompensation;
import com.bootcamp.cardservice.model.MovementType;
import com.bootcamp.cardservice.repository.CardRepository;
import com.bootcamp.cardservice.repository.MovementCompensationRepository;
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
 * <p>Nota sobre atomicidad de consume() en CREDIT: creditLimit es inmutable una vez que la
 * tarjeta tiene algun movimiento (update() lo bloquea en ese caso - ver mas abajo), asi que
 * leerlo antes del update atomico y usarlo como constante en el filtro es seguro: no puede
 * cambiar por debajo mientras se procesa el consumo.
 */
@Service
public class CardServiceImpl implements CardService {

    private static final Logger log = LoggerFactory.getLogger(CardServiceImpl.class);

    private final CardRepository cardRepository;
    private final MovementRepository movementRepository;
    private final MovementCompensationRepository movementCompensationRepository;
    private final ReactiveMongoTemplate mongoTemplate;
    private final CustomerClient customerClient;
    private final CreditClient creditClient;
    private final AccountClient accountClient;
    private final CardEventPublisher eventPublisher;

    /** Inyecta repositorios, la plantilla Mongo para updates atomicos, los clientes
     * de customer-service/credit-service/account-service y el productor de eventos a Kafka
     * (Entrega 2 de yanki-service). */
    public CardServiceImpl(
            CardRepository cardRepository,
            MovementRepository movementRepository,
            MovementCompensationRepository movementCompensationRepository,
            ReactiveMongoTemplate mongoTemplate,
            CustomerClient customerClient,
            CreditClient creditClient,
            AccountClient accountClient,
            CardEventPublisher eventPublisher) {
        this.cardRepository = cardRepository;
        this.movementRepository = movementRepository;
        this.movementCompensationRepository = movementCompensationRepository;
        this.mongoTemplate = mongoTemplate;
        this.customerClient = customerClient;
        this.creditClient = creditClient;
        this.accountClient = accountClient;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Mono<CardResponse> create(CardRequest request) {
        return customerClient.getCustomer(request.customerId())
                .then(Mono.defer(() -> validateNoOverdueDebt(request.customerId())))
                .then(Mono.defer(() -> validateCardTypeRequest(request)))
                .then(Mono.defer(() -> cardRepository.save(CardMapper.toEntity(request))))
                .doOnNext(saved -> {
                    log.info("Tarjeta creada id={} customerId={} cardType={}",
                            saved.getId(), saved.getCustomerId(), saved.getCardType());
                    eventPublisher.publish(saved, CardEventType.CREATED);
                })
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

    /**
     * CREDIT exige creditLimit (sin accountId); DEBIT exige accountId de una cuenta existente
     * que pertenezca al mismo cliente (sin creditLimit) - D8, Fase III. Los chequeos locales
     * (baratos) van antes que la validacion remota de la cuenta.
     */
    private Mono<Void> validateCardTypeRequest(CardRequest request) {
        return Mono.defer(() -> {
            if (request.cardType() == CardType.CREDIT) {
                if (request.creditLimit() == null) {
                    return Mono.error(new InvalidBusinessRuleException(
                            "creditLimit es obligatorio para una tarjeta de credito"));
                }
                if (request.accountId() != null && !request.accountId().isBlank()) {
                    return Mono.error(new InvalidBusinessRuleException(
                            "Una tarjeta de credito no admite accountId"));
                }
                return Mono.empty();
            }
            if (request.creditLimit() != null) {
                return Mono.error(new InvalidBusinessRuleException(
                        "Una tarjeta de debito no admite creditLimit"));
            }
            if (request.accountId() == null || request.accountId().isBlank()) {
                return Mono.error(new InvalidBusinessRuleException(
                        "accountId es obligatorio para una tarjeta de debito"));
            }
            return validateAccountOwnership(request.customerId(), request.accountId());
        });
    }

    private Mono<Void> validateAccountOwnership(String customerId, String accountId) {
        return accountClient.getAccount(accountId)
                .flatMap(account -> account.holders().contains(customerId)
                        ? Mono.<Void>empty()
                        : Mono.error(new InvalidBusinessRuleException(
                                "La cuenta " + accountId + " no pertenece al cliente "
                                        + customerId)));
    }

    @Override
    public Flux<CardResponse> findAll(String customerId) {
        Flux<Card> cards = customerId == null || customerId.isBlank()
                ? cardRepository.findAll()
                : cardRepository.findByCustomerId(customerId);
        return cards.map(CardMapper::toResponse);
    }

    @Override
    public Mono<Boolean> hasCardForCustomer(String customerId) {
        return cardRepository.findByCustomerIdAndCardType(customerId, CardType.CREDIT)
                .hasElements();
    }

    @Override
    public Mono<CardResponse> findById(String id) {
        return findEntityById(id).map(CardMapper::toResponse);
    }

    @Override
    public Mono<CardResponse> update(String id, CardUpdateRequest request) {
        return findEntityById(id)
                .flatMap(existing -> {
                    if (existing.getCardType() != CardType.CREDIT) {
                        return Mono.<Card>error(new InvalidBusinessRuleException(
                                "Las tarjetas de debito no tienen creditLimit para actualizar"));
                    }
                    return movementRepository.existsByCardId(id)
                            .flatMap(hasMovements -> {
                                if (hasMovements) {
                                    return Mono.<Card>error(new InvalidBusinessRuleException(
                                            "No se puede modificar una tarjeta que ya tiene "
                                                    + "movimientos"));
                                }
                                existing.setCreditLimit(request.creditLimit());
                                return cardRepository.save(existing);
                            });
                })
                .doOnNext(saved -> {
                    log.info("Tarjeta actualizada id={}", saved.getId());
                    eventPublisher.publish(saved, CardEventType.UPDATED);
                })
                .map(CardMapper::toResponse);
    }

    @Override
    public Mono<Void> delete(String id) {
        return findEntityById(id)
                .flatMap(card -> {
                    boolean hasBalance = card.getUsedAmount() != null
                            && card.getUsedAmount().compareTo(BigDecimal.ZERO) != 0;
                    if (hasBalance) {
                        return Mono.<Card>error(new InvalidBusinessRuleException(
                                "No se puede eliminar una tarjeta con saldo consumido "
                                        + "pendiente de pago"));
                    }
                    return Mono.just(card);
                })
                .flatMap(card -> cardRepository.delete(card).thenReturn(card))
                .doOnNext(card -> {
                    log.info("Tarjeta eliminada id={}", id);
                    eventPublisher.publish(card, CardEventType.DELETED);
                })
                .then();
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
                .switchIfEmpty(Mono.defer(() -> executeMovementOrRejectReplay(
                        cardId, request, idempotencyKey, type)));
    }

    /**
     * Si esta Idempotency-Key ya se intento con una compra de debito y termino compensada,
     * rechaza el reintento con un error explicito en vez de dejarlo pasar: account-service es
     * idempotente por clave y devolveria el retiro ya cacheado SIN volver a debitar, pero el
     * movimiento local si se registraria de nuevo - una compra "gratis". Mismo espiritu que el
     * "reintentar con clave nueva" ya documentado para transferencias y para pagos de credito de
     * terceros, resuelto aca con {@link MovementCompensation} en vez de una consulta remota a
     * account-service.
     */
    private Mono<MovementResponse> executeMovementOrRejectReplay(
            String cardId, MovementRequest request, String idempotencyKey, MovementType type) {
        return movementCompensationRepository.findByIdempotencyKey(idempotencyKey)
                .flatMap(existing -> Mono.<MovementResponse>error(new InvalidBusinessRuleException(
                        "Este movimiento ya se intento con esta Idempotency-Key y no se pudo "
                                + "completar (se revirtio el debito) - reintente con una clave "
                                + "nueva")))
                .switchIfEmpty(Mono.defer(() -> findEntityById(cardId)
                        .flatMap(card -> dispatchMovement(card, request, idempotencyKey, type))));
    }

    /** CREDIT sigue el flujo local de siempre (saldo propio). DEBIT no tiene deuda que pagar
     * (rechaza PAYMENT) y una compra debita la cuenta asociada de verdad (D8, Fase III). */
    private Mono<MovementResponse> dispatchMovement(
            Card card, MovementRequest request, String idempotencyKey, MovementType type) {
        if (card.getCardType() == CardType.DEBIT) {
            if (type == MovementType.PAYMENT) {
                return Mono.error(new InvalidBusinessRuleException(
                        "Las tarjetas de debito no tienen deuda que pagar"));
            }
            return executeDebitPurchase(card, request.amount(), idempotencyKey);
        }
        return executeCreditMovement(card, request.amount(), idempotencyKey, type);
    }

    private Mono<MovementResponse> executeCreditMovement(
            Card card, BigDecimal amount, String idempotencyKey, MovementType type) {
        return applyMovement(card, amount, type)
                .flatMap(updatedCard -> recordMovement(updatedCard, amount, idempotencyKey, type))
                .doOnNext(movement -> log.info(
                        "Movimiento {} registrado cardId={}", type, card.getId()))
                .map(MovementMapper::toResponse);
    }

    /**
     * Orden: debita la cuenta asociada (remoto, mueve plata real) -> registra la compra local.
     * Si el registro local falla despues de debitar, compensa revirtiendo el debito (Saga local
     * con compensacion cross-servicio - D6/D7, mismo patron que credit-service).
     */
    private Mono<MovementResponse> executeDebitPurchase(
            Card card, BigDecimal amount, String idempotencyKey) {
        return accountClient.withdraw(card.getAccountId(), amount, idempotencyKey + ":withdrawal")
                .then(Mono.defer(() -> recordMovement(
                                card, amount, idempotencyKey, MovementType.CONSUMPTION)
                        .doOnNext(movement -> log.info(
                                "Compra con debito registrada cardId={}", card.getId()))
                        .map(MovementMapper::toResponse)
                        .onErrorResume(ex -> compensateDebit(card, amount, idempotencyKey, ex))));
    }

    /**
     * La compra no se pudo registrar localmente despues de haber debitado: revierte el debito
     * con un deposito compensatorio y deja constancia en {@link MovementCompensation} para poder
     * rechazar un reintento con la misma clave (ver {@link #executeMovementOrRejectReplay}). Si
     * la propia compensacion fallara, es el unico caso real de inconsistencia posible: se loguea
     * como fallo critico para revision manual, pero igual se propaga el error original.
     */
    private Mono<MovementResponse> compensateDebit(
            Card card, BigDecimal amount, String idempotencyKey, Throwable cause) {
        log.error("Compra con debito fallo tras debitar la cuenta {} - compensando el debito. "
                + "idempotencyKey={}", card.getAccountId(), idempotencyKey, cause);
        Mono<Void> compensation = accountClient
                .deposit(card.getAccountId(), amount, idempotencyKey + ":compensation")
                .doOnSuccess(v -> log.warn(
                        "Compensacion aplicada: se revirtio el debito de {} en la cuenta {}",
                        amount, card.getAccountId()))
                .then(Mono.defer(() -> recordCompensation(card.getId(), amount, idempotencyKey)))
                .onErrorResume(compensationFailure -> {
                    log.error("FALLO CRITICO: no se pudo compensar la compra con debito de la "
                            + "cuenta {} (idempotencyKey={}) - queda con el debito aplicado sin "
                            + "revertir, requiere revision manual", card.getAccountId(),
                            idempotencyKey, compensationFailure);
                    return Mono.empty();
                })
                .then();
        return compensation.then(Mono.<MovementResponse>error(cause));
    }

    private Mono<MovementCompensation> recordCompensation(
            String cardId, BigDecimal amount, String idempotencyKey) {
        MovementCompensation record = MovementCompensation.builder()
                .cardId(cardId)
                .amount(amount)
                .timestamp(Instant.now())
                .idempotencyKey(idempotencyKey)
                .build();
        return movementCompensationRepository.save(record);
    }

    private Mono<Card> findEntityById(String id) {
        return cardRepository.findById(id)
                .switchIfEmpty(Mono.defer(() -> Mono.error(new CardNotFoundException(id))));
    }

    /**
     * Consumo: filtro atomico usedAmount &lt;= (creditLimit - amount), para no superar nunca el
     * limite. Pago: filtro atomico usedAmount &gt;= amount, para no pagar mas de lo adeudado.
     * Ambos casos son comparaciones simples campo-vs-constante, seguras de expresar como
     * Criteria de Mongo sin necesitar $expr. Solo aplica a CREDIT (DEBIT se maneja aparte, ver
     * siguiente paso).
     */
    private Mono<Card> applyMovement(Card card, BigDecimal amount, MovementType type) {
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
                .findAndModify(query, update, options, Card.class)
                .switchIfEmpty(Mono.defer(() -> type == MovementType.CONSUMPTION
                        ? Mono.error(new InsufficientCreditException(card.getId()))
                        : Mono.error(new InvalidBusinessRuleException(
                                "No se puede pagar mas de lo adeudado en la tarjeta "
                                        + card.getId()))));
    }

    private Mono<Movement> recordMovement(
            Card card, BigDecimal amount, String idempotencyKey, MovementType type) {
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
