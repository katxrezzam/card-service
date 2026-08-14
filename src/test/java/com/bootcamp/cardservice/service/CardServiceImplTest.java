package com.bootcamp.cardservice.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.bootcamp.cardservice.client.CreditClient;
import com.bootcamp.cardservice.client.CustomerClient;
import com.bootcamp.cardservice.dto.CardRequest;
import com.bootcamp.cardservice.dto.CardUpdateRequest;
import com.bootcamp.cardservice.dto.CustomerInfo;
import com.bootcamp.cardservice.dto.MovementRequest;
import com.bootcamp.cardservice.exception.CardNotFoundException;
import com.bootcamp.cardservice.exception.InsufficientCreditException;
import com.bootcamp.cardservice.exception.InvalidBusinessRuleException;
import com.bootcamp.cardservice.model.CreditCard;
import com.bootcamp.cardservice.model.CustomerType;
import com.bootcamp.cardservice.model.Movement;
import com.bootcamp.cardservice.repository.CardRepository;
import com.bootcamp.cardservice.repository.MovementRepository;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class CardServiceImplTest {

    @Mock
    private CardRepository cardRepository;
    @Mock
    private MovementRepository movementRepository;
    @Mock
    private ReactiveMongoTemplate mongoTemplate;
    @Mock
    private CustomerClient customerClient;
    @Mock
    private CreditClient creditClient;

    private CardServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CardServiceImpl(cardRepository, movementRepository, mongoTemplate, customerClient, creditClient);
    }

    private CreditCard card(String usedAmount) {
        return CreditCard.builder()
                .id("card1")
                .customerId("cust1")
                .creditLimit(new BigDecimal("500.00"))
                .usedAmount(new BigDecimal(usedAmount))
                .build();
    }

    @Test
    void create_clienteValido_creaLaTarjeta() {
        CardRequest request = new CardRequest("cust1", new BigDecimal("500.00"));
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(false));
        when(cardRepository.save(any(CreditCard.class))).thenReturn(Mono.just(card("0.00")));

        StepVerifier.create(service.create(request))
                .expectNextMatches(response -> "card1".equals(response.id())
                        && response.availableCredit().compareTo(new BigDecimal("500.00")) == 0)
                .verifyComplete();
    }

    @Test
    void create_conDeudaVencida_falla() {
        CardRequest request = new CardRequest("cust1", new BigDecimal("500.00"));
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(true));

        StepVerifier.create(service.create(request))
                .expectError(InvalidBusinessRuleException.class)
                .verify();

        org.mockito.Mockito.verify(cardRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void create_creditServiceCaido_propagaError() {
        CardRequest request = new CardRequest("cust1", new BigDecimal("500.00"));
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.error(
                new com.bootcamp.cardservice.exception.CreditServiceUnavailableException(
                        "cust1", new RuntimeException("timeout"))));

        StepVerifier.create(service.create(request))
                .expectError(com.bootcamp.cardservice.exception.CreditServiceUnavailableException.class)
                .verify();

        org.mockito.Mockito.verify(cardRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void findById_inexistente_falla() {
        when(cardRepository.findById("no-existe")).thenReturn(Mono.empty());

        StepVerifier.create(service.findById("no-existe"))
                .expectError(CardNotFoundException.class)
                .verify();
    }

    // consumido por account-service (CardClient) para el requisito de tarjeta de los perfiles VIP/PYME
    @Test
    void hasCardForCustomer_conTarjeta_devuelveTrue() {
        when(cardRepository.findByCustomerId("cust1")).thenReturn(reactor.core.publisher.Flux.just(card("0.00")));

        StepVerifier.create(service.hasCardForCustomer("cust1"))
                .expectNext(true)
                .verifyComplete();
    }

    @Test
    void hasCardForCustomer_sinTarjeta_devuelveFalse() {
        when(cardRepository.findByCustomerId("cust-sin-tarjeta")).thenReturn(reactor.core.publisher.Flux.empty());

        StepVerifier.create(service.hasCardForCustomer("cust-sin-tarjeta"))
                .expectNext(false)
                .verifyComplete();
    }

    @Test
    void update_conMovimientos_falla() {
        when(cardRepository.findById("card1")).thenReturn(Mono.just(card("0.00")));
        when(movementRepository.existsByCardId("card1")).thenReturn(Mono.just(true));

        StepVerifier.create(service.update("card1", new CardUpdateRequest(new BigDecimal("1000.00"))))
                .expectError(InvalidBusinessRuleException.class)
                .verify();
    }

    @Test
    void update_sinMovimientos_actualizaElLimite() {
        CreditCard existing = card("0.00");
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(movementRepository.existsByCardId("card1")).thenReturn(Mono.just(false));
        when(cardRepository.save(existing)).thenReturn(Mono.just(existing));

        StepVerifier.create(service.update("card1", new CardUpdateRequest(new BigDecimal("1000.00"))))
                .expectNextMatches(response -> response.creditLimit().compareTo(new BigDecimal("1000.00")) == 0)
                .verifyComplete();
    }

    @Test
    void delete_conSaldoUsado_falla() {
        when(cardRepository.findById("card1")).thenReturn(Mono.just(card("100.00")));

        StepVerifier.create(service.delete("card1"))
                .expectError(InvalidBusinessRuleException.class)
                .verify();
    }

    @Test
    void delete_sinSaldoUsado_elimina() {
        CreditCard existing = card("0.00");
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(cardRepository.delete(existing)).thenReturn(Mono.empty());

        StepVerifier.create(service.delete("card1")).verifyComplete();
    }

    @Test
    void consume_sinIdempotencyKey_falla() {
        StepVerifier.create(service.consume("card1", new MovementRequest(new BigDecimal("50.00")), null))
                .expectError(InvalidBusinessRuleException.class)
                .verify();
    }

    @Test
    void consume_conClaveYaUsada_devuelveElMovimientoExistente() {
        Movement existing = Movement.builder().id("mv1").cardId("card1")
                .type(com.bootcamp.cardservice.model.MovementType.CONSUMPTION)
                .amount(new BigDecimal("50.00")).usedAmountAfter(new BigDecimal("50.00"))
                .timestamp(Instant.now()).idempotencyKey("key-1").build();
        when(movementRepository.findByIdempotencyKey("key-1")).thenReturn(Mono.just(existing));

        StepVerifier.create(service.consume("card1", new MovementRequest(new BigDecimal("50.00")), "key-1"))
                .expectNextMatches(response -> "mv1".equals(response.id()))
                .verifyComplete();
    }

    @Test
    void consume_superaElLimiteDisponible_falla() {
        CreditCard existing = card("480.00"); // limite 500, disponible 20
        when(movementRepository.findByIdempotencyKey("key-2")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(CreditCard.class)))
                .thenReturn(Mono.empty());

        StepVerifier.create(service.consume("card1", new MovementRequest(new BigDecimal("50.00")), "key-2"))
                .expectError(InsufficientCreditException.class)
                .verify();
    }

    @Test
    void consume_valido_actualizaUsedAmountYRegistraMovimiento() {
        CreditCard existing = card("0.00");
        CreditCard afterConsumption = card("100.00");
        Movement saved = Movement.builder().id("mv2").cardId("card1")
                .type(com.bootcamp.cardservice.model.MovementType.CONSUMPTION)
                .amount(new BigDecimal("100.00")).usedAmountAfter(new BigDecimal("100.00"))
                .timestamp(Instant.now()).idempotencyKey("key-3").build();

        when(movementRepository.findByIdempotencyKey("key-3")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(CreditCard.class)))
                .thenReturn(Mono.just(afterConsumption));
        when(movementRepository.save(any(Movement.class))).thenReturn(Mono.just(saved));

        StepVerifier.create(service.consume("card1", new MovementRequest(new BigDecimal("100.00")), "key-3"))
                .expectNextMatches(response -> "mv2".equals(response.id())
                        && response.usedAmountAfter().compareTo(new BigDecimal("100.00")) == 0)
                .verifyComplete();
    }

    @Test
    void pay_masDeLoAdeudado_falla() {
        CreditCard existing = card("50.00");
        when(movementRepository.findByIdempotencyKey("key-4")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(CreditCard.class)))
                .thenReturn(Mono.empty());

        StepVerifier.create(service.pay("card1", new MovementRequest(new BigDecimal("100.00")), "key-4"))
                .expectError(InvalidBusinessRuleException.class)
                .verify();
    }

    @Test
    void pay_valido_reduceUsedAmount() {
        CreditCard existing = card("100.00");
        CreditCard afterPayment = card("0.00");
        Movement saved = Movement.builder().id("mv3").cardId("card1")
                .type(com.bootcamp.cardservice.model.MovementType.PAYMENT)
                .amount(new BigDecimal("100.00")).usedAmountAfter(BigDecimal.ZERO)
                .timestamp(Instant.now()).idempotencyKey("key-5").build();

        when(movementRepository.findByIdempotencyKey("key-5")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(CreditCard.class)))
                .thenReturn(Mono.just(afterPayment));
        when(movementRepository.save(any(Movement.class))).thenReturn(Mono.just(saved));

        StepVerifier.create(service.pay("card1", new MovementRequest(new BigDecimal("100.00")), "key-5"))
                .expectNextMatches(response -> response.usedAmountAfter().compareTo(BigDecimal.ZERO) == 0)
                .verifyComplete();
    }

    @Test
    void findMovements_tarjetaExistente_retornaLista() {
        when(cardRepository.findById("card1")).thenReturn(Mono.just(card("0.00")));
        Movement m = Movement.builder().id("mv1").cardId("card1")
                .type(com.bootcamp.cardservice.model.MovementType.CONSUMPTION)
                .amount(BigDecimal.TEN).usedAmountAfter(BigDecimal.TEN).timestamp(Instant.now()).build();
        when(movementRepository.findByCardId("card1")).thenReturn(reactor.core.publisher.Flux.just(m));

        StepVerifier.create(service.findMovements("card1", null, null, null))
                .expectNextCount(1)
                .verifyComplete();
    }

    @Test
    void findMovements_conLimit_devuelveLosUltimosNOrdenados() {
        when(cardRepository.findById("card1")).thenReturn(Mono.just(card("0.00")));
        Movement m1 = Movement.builder().id("mv1").cardId("card1")
                .type(com.bootcamp.cardservice.model.MovementType.CONSUMPTION)
                .amount(BigDecimal.TEN).usedAmountAfter(BigDecimal.TEN).timestamp(Instant.now()).build();
        when(movementRepository.findByCardIdOrderByTimestampDesc("card1"))
                .thenReturn(reactor.core.publisher.Flux.just(m1));

        StepVerifier.create(service.findMovements("card1", null, null, 10))
                .expectNextCount(1)
                .verifyComplete();

        org.mockito.Mockito.verify(movementRepository, org.mockito.Mockito.never())
                .findByCardId(any());
    }

    @Test
    void findMovements_conRangoDeFechas_filtraPorIntervalo() {
        when(cardRepository.findById("card1")).thenReturn(Mono.just(card("0.00")));
        Movement m1 = Movement.builder().id("mv1").cardId("card1")
                .type(com.bootcamp.cardservice.model.MovementType.CONSUMPTION)
                .amount(BigDecimal.TEN).usedAmountAfter(BigDecimal.TEN).timestamp(Instant.now()).build();
        Instant from = Instant.now().minusSeconds(3600);
        Instant to = Instant.now();
        when(movementRepository.findByCardIdAndTimestampBetween("card1", from, to))
                .thenReturn(reactor.core.publisher.Flux.just(m1));

        StepVerifier.create(service.findMovements("card1", from, to, null))
                .expectNextCount(1)
                .verifyComplete();

        org.mockito.Mockito.verify(movementRepository, org.mockito.Mockito.never())
                .findByCardId(any());
    }

    @Test
    void findAll_conCustomerId_filtraPorCliente() {
        when(cardRepository.findByCustomerId("cust1"))
                .thenReturn(reactor.core.publisher.Flux.just(card("0.00")));

        StepVerifier.create(service.findAll("cust1"))
                .expectNextCount(1)
                .verifyComplete();

        org.mockito.Mockito.verify(cardRepository, org.mockito.Mockito.never()).findAll();
    }
}
