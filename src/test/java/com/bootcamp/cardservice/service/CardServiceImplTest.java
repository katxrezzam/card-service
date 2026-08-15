package com.bootcamp.cardservice.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bootcamp.cardservice.client.AccountClient;
import com.bootcamp.cardservice.client.CreditClient;
import com.bootcamp.cardservice.client.CustomerClient;
import com.bootcamp.cardservice.dto.AccountInfo;
import com.bootcamp.cardservice.dto.CardRequest;
import com.bootcamp.cardservice.dto.CardUpdateRequest;
import com.bootcamp.cardservice.dto.CustomerInfo;
import com.bootcamp.cardservice.dto.MovementRequest;
import com.bootcamp.cardservice.event.CardEventPublisher;
import com.bootcamp.cardservice.exception.AccountDebitRejectedException;
import com.bootcamp.cardservice.exception.CardNotFoundException;
import com.bootcamp.cardservice.exception.InsufficientCreditException;
import com.bootcamp.cardservice.exception.InvalidBusinessRuleException;
import com.bootcamp.cardservice.model.Card;
import com.bootcamp.cardservice.model.CardType;
import com.bootcamp.cardservice.model.CustomerType;
import com.bootcamp.cardservice.model.Movement;
import com.bootcamp.cardservice.model.MovementCompensation;
import com.bootcamp.cardservice.repository.CardRepository;
import com.bootcamp.cardservice.repository.MovementCompensationRepository;
import com.bootcamp.cardservice.repository.MovementRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class CardServiceImplTest {

    @Mock
    private CardRepository cardRepository;
    @Mock
    private MovementRepository movementRepository;
    @Mock
    private MovementCompensationRepository movementCompensationRepository;
    @Mock
    private ReactiveMongoTemplate mongoTemplate;
    @Mock
    private CustomerClient customerClient;
    @Mock
    private CreditClient creditClient;
    @Mock
    private AccountClient accountClient;
    @Mock
    private CardEventPublisher eventPublisher;

    private CardServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CardServiceImpl(cardRepository, movementRepository,
                movementCompensationRepository, mongoTemplate, customerClient, creditClient,
                accountClient, eventPublisher);
        // default: ninguna Idempotency-Key esta compensada - los tests puntuales que necesiten
        // lo contrario lo sobreescriben.
        lenient().when(movementCompensationRepository.findByIdempotencyKey(any()))
                .thenReturn(Mono.empty());
    }

    private Card creditCard(String usedAmount) {
        return Card.builder()
                .id("card1")
                .customerId("cust1")
                .cardType(CardType.CREDIT)
                .creditLimit(new BigDecimal("500.00"))
                .usedAmount(new BigDecimal(usedAmount))
                .build();
    }

    private Card debitCard() {
        return Card.builder()
                .id("card1")
                .customerId("cust1")
                .cardType(CardType.DEBIT)
                .accountId("acc1")
                .build();
    }

    // ---------- create: CREDIT ----------

    @Test
    void create_creditoClienteValido_creaLaTarjeta() {
        CardRequest request = new CardRequest("cust1", CardType.CREDIT, new BigDecimal("500.00"), null);
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(false));
        when(cardRepository.save(any(Card.class))).thenReturn(Mono.just(creditCard("0.00")));

        StepVerifier.create(service.create(request))
                .expectNextMatches(response -> "card1".equals(response.id())
                        && response.cardType() == CardType.CREDIT
                        && response.availableCredit().compareTo(new BigDecimal("500.00")) == 0)
                .verifyComplete();
    }

    @Test
    void create_creditoSinCreditLimit_falla() {
        CardRequest request = new CardRequest("cust1", CardType.CREDIT, null, null);
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(false));

        StepVerifier.create(service.create(request))
                .expectError(InvalidBusinessRuleException.class)
                .verify();

        verify(cardRepository, never()).save(any());
    }

    @Test
    void create_creditoConAccountId_falla() {
        CardRequest request = new CardRequest("cust1", CardType.CREDIT, new BigDecimal("500.00"), "acc1");
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(false));

        StepVerifier.create(service.create(request))
                .expectError(InvalidBusinessRuleException.class)
                .verify();

        verify(cardRepository, never()).save(any());
    }

    @Test
    void create_conDeudaVencida_falla() {
        CardRequest request = new CardRequest("cust1", CardType.CREDIT, new BigDecimal("500.00"), null);
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(true));

        StepVerifier.create(service.create(request))
                .expectError(InvalidBusinessRuleException.class)
                .verify();

        verify(cardRepository, never()).save(any());
    }

    @Test
    void create_creditServiceCaido_propagaError() {
        CardRequest request = new CardRequest("cust1", CardType.CREDIT, new BigDecimal("500.00"), null);
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.error(
                new com.bootcamp.cardservice.exception.CreditServiceUnavailableException(
                        "cust1", new RuntimeException("timeout"))));

        StepVerifier.create(service.create(request))
                .expectError(com.bootcamp.cardservice.exception.CreditServiceUnavailableException.class)
                .verify();

        verify(cardRepository, never()).save(any());
    }

    // ---------- create: DEBIT (D8, Fase III) ----------

    @Test
    void create_debitoCuentaPropia_creaLaTarjeta() {
        CardRequest request = new CardRequest("cust1", CardType.DEBIT, null, "acc1");
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(false));
        when(accountClient.getAccount("acc1")).thenReturn(Mono.just(new AccountInfo("acc1", List.of("cust1"))));
        when(cardRepository.save(any(Card.class))).thenReturn(Mono.just(debitCard()));

        StepVerifier.create(service.create(request))
                .expectNextMatches(response -> "card1".equals(response.id())
                        && response.cardType() == CardType.DEBIT
                        && "acc1".equals(response.accountId())
                        && response.availableCredit() == null)
                .verifyComplete();
    }

    @Test
    void create_debitoCuentaDeOtroCliente_falla() {
        CardRequest request = new CardRequest("cust1", CardType.DEBIT, null, "acc1");
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(false));
        when(accountClient.getAccount("acc1")).thenReturn(Mono.just(new AccountInfo("acc1", List.of("cust-otro"))));

        StepVerifier.create(service.create(request))
                .expectError(InvalidBusinessRuleException.class)
                .verify();

        verify(cardRepository, never()).save(any());
    }

    @Test
    void create_debitoSinAccountId_falla() {
        CardRequest request = new CardRequest("cust1", CardType.DEBIT, null, null);
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(false));

        StepVerifier.create(service.create(request))
                .expectError(InvalidBusinessRuleException.class)
                .verify();

        verify(accountClient, never()).getAccount(any());
        verify(cardRepository, never()).save(any());
    }

    @Test
    void create_debitoConCreditLimit_falla() {
        CardRequest request = new CardRequest("cust1", CardType.DEBIT, new BigDecimal("100.00"), "acc1");
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(false));

        StepVerifier.create(service.create(request))
                .expectError(InvalidBusinessRuleException.class)
                .verify();

        verify(accountClient, never()).getAccount(any());
        verify(cardRepository, never()).save(any());
    }

    @Test
    void create_debitoCuentaInexistente_falla() {
        CardRequest request = new CardRequest("cust1", CardType.DEBIT, null, "acc-fantasma");
        when(customerClient.getCustomer("cust1")).thenReturn(Mono.just(new CustomerInfo("cust1", CustomerType.PERSONAL)));
        when(creditClient.hasOverdueDebt("cust1")).thenReturn(Mono.just(false));
        when(accountClient.getAccount("acc-fantasma")).thenReturn(Mono.error(
                new com.bootcamp.cardservice.exception.AccountNotFoundException("acc-fantasma")));

        StepVerifier.create(service.create(request))
                .expectError(com.bootcamp.cardservice.exception.AccountNotFoundException.class)
                .verify();

        verify(cardRepository, never()).save(any());
    }

    @Test
    void findById_inexistente_falla() {
        when(cardRepository.findById("no-existe")).thenReturn(Mono.empty());

        StepVerifier.create(service.findById("no-existe"))
                .expectError(CardNotFoundException.class)
                .verify();
    }

    // ---------- hasCardForCustomer (consumido por account-service para VIP/PYME) ----------

    @Test
    void hasCardForCustomer_conTarjetaDeCredito_devuelveTrue() {
        when(cardRepository.findByCustomerIdAndCardType("cust1", CardType.CREDIT))
                .thenReturn(reactor.core.publisher.Flux.just(creditCard("0.00")));

        StepVerifier.create(service.hasCardForCustomer("cust1"))
                .expectNext(true)
                .verifyComplete();
    }

    @Test
    void hasCardForCustomer_soloConTarjetaDeDebito_devuelveFalse() {
        // una tarjeta de debito no cuenta para el requisito VIP/PYME de "tarjeta de credito"
        when(cardRepository.findByCustomerIdAndCardType("cust1", CardType.CREDIT))
                .thenReturn(reactor.core.publisher.Flux.empty());

        StepVerifier.create(service.hasCardForCustomer("cust1"))
                .expectNext(false)
                .verifyComplete();
    }

    @Test
    void hasCardForCustomer_sinTarjeta_devuelveFalse() {
        when(cardRepository.findByCustomerIdAndCardType("cust-sin-tarjeta", CardType.CREDIT))
                .thenReturn(reactor.core.publisher.Flux.empty());

        StepVerifier.create(service.hasCardForCustomer("cust-sin-tarjeta"))
                .expectNext(false)
                .verifyComplete();
    }

    // ---------- update ----------

    @Test
    void update_conMovimientos_falla() {
        when(cardRepository.findById("card1")).thenReturn(Mono.just(creditCard("0.00")));
        when(movementRepository.existsByCardId("card1")).thenReturn(Mono.just(true));

        StepVerifier.create(service.update("card1", new CardUpdateRequest(new BigDecimal("1000.00"))))
                .expectError(InvalidBusinessRuleException.class)
                .verify();
    }

    @Test
    void update_sinMovimientos_actualizaElLimite() {
        Card existing = creditCard("0.00");
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(movementRepository.existsByCardId("card1")).thenReturn(Mono.just(false));
        when(cardRepository.save(existing)).thenReturn(Mono.just(existing));

        StepVerifier.create(service.update("card1", new CardUpdateRequest(new BigDecimal("1000.00"))))
                .expectNextMatches(response -> response.creditLimit().compareTo(new BigDecimal("1000.00")) == 0)
                .verifyComplete();
    }

    @Test
    void update_tarjetaDeDebito_falla() {
        when(cardRepository.findById("card1")).thenReturn(Mono.just(debitCard()));

        StepVerifier.create(service.update("card1", new CardUpdateRequest(new BigDecimal("1000.00"))))
                .expectError(InvalidBusinessRuleException.class)
                .verify();

        verify(movementRepository, never()).existsByCardId(any());
    }

    // ---------- delete ----------

    @Test
    void delete_conSaldoUsado_falla() {
        when(cardRepository.findById("card1")).thenReturn(Mono.just(creditCard("100.00")));

        StepVerifier.create(service.delete("card1"))
                .expectError(InvalidBusinessRuleException.class)
                .verify();
    }

    @Test
    void delete_sinSaldoUsado_elimina() {
        Card existing = creditCard("0.00");
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(cardRepository.delete(existing)).thenReturn(Mono.empty());

        StepVerifier.create(service.delete("card1")).verifyComplete();
    }

    // ---------- consume / pay (CREDIT) ----------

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
        Card existing = creditCard("480.00"); // limite 500, disponible 20
        when(movementRepository.findByIdempotencyKey("key-2")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Card.class)))
                .thenReturn(Mono.empty());

        StepVerifier.create(service.consume("card1", new MovementRequest(new BigDecimal("50.00")), "key-2"))
                .expectError(InsufficientCreditException.class)
                .verify();
    }

    @Test
    void consume_valido_actualizaUsedAmountYRegistraMovimiento() {
        Card existing = creditCard("0.00");
        Card afterConsumption = creditCard("100.00");
        Movement saved = Movement.builder().id("mv2").cardId("card1")
                .type(com.bootcamp.cardservice.model.MovementType.CONSUMPTION)
                .amount(new BigDecimal("100.00")).usedAmountAfter(new BigDecimal("100.00"))
                .timestamp(Instant.now()).idempotencyKey("key-3").build();

        when(movementRepository.findByIdempotencyKey("key-3")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Card.class)))
                .thenReturn(Mono.just(afterConsumption));
        when(movementRepository.save(any(Movement.class))).thenReturn(Mono.just(saved));

        StepVerifier.create(service.consume("card1", new MovementRequest(new BigDecimal("100.00")), "key-3"))
                .expectNextMatches(response -> "mv2".equals(response.id())
                        && response.usedAmountAfter().compareTo(new BigDecimal("100.00")) == 0)
                .verifyComplete();
    }

    @Test
    void pay_masDeLoAdeudado_falla() {
        Card existing = creditCard("50.00");
        when(movementRepository.findByIdempotencyKey("key-4")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Card.class)))
                .thenReturn(Mono.empty());

        StepVerifier.create(service.pay("card1", new MovementRequest(new BigDecimal("100.00")), "key-4"))
                .expectError(InvalidBusinessRuleException.class)
                .verify();
    }

    @Test
    void pay_valido_reduceUsedAmount() {
        Card existing = creditCard("100.00");
        Card afterPayment = creditCard("0.00");
        Movement saved = Movement.builder().id("mv3").cardId("card1")
                .type(com.bootcamp.cardservice.model.MovementType.PAYMENT)
                .amount(new BigDecimal("100.00")).usedAmountAfter(BigDecimal.ZERO)
                .timestamp(Instant.now()).idempotencyKey("key-5").build();

        when(movementRepository.findByIdempotencyKey("key-5")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(existing));
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Card.class)))
                .thenReturn(Mono.just(afterPayment));
        when(movementRepository.save(any(Movement.class))).thenReturn(Mono.just(saved));

        StepVerifier.create(service.pay("card1", new MovementRequest(new BigDecimal("100.00")), "key-5"))
                .expectNextMatches(response -> response.usedAmountAfter().compareTo(BigDecimal.ZERO) == 0)
                .verifyComplete();
    }

    // ---------- consume / pay (DEBIT, D8 Fase III) ----------

    @Test
    void consume_debitoValido_debitaLaCuentaYRegistraLaCompra() {
        Card card = debitCard();
        Movement saved = Movement.builder().id("mv10").cardId("card1")
                .type(com.bootcamp.cardservice.model.MovementType.CONSUMPTION)
                .amount(new BigDecimal("30.00")).timestamp(Instant.now())
                .idempotencyKey("key-d1").build();

        when(movementRepository.findByIdempotencyKey("key-d1")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(card));
        when(accountClient.withdraw("acc1", new BigDecimal("30.00"), "key-d1:withdrawal"))
                .thenReturn(Mono.empty());
        when(movementRepository.save(any(Movement.class))).thenReturn(Mono.just(saved));

        StepVerifier.create(service.consume("card1", new MovementRequest(new BigDecimal("30.00")), "key-d1"))
                .expectNextMatches(response -> "mv10".equals(response.id()))
                .verifyComplete();

        verify(accountClient).withdraw("acc1", new BigDecimal("30.00"), "key-d1:withdrawal");
        verify(mongoTemplate, never()).findAndModify(any(), any(), any(), eq(Card.class));
    }

    @Test
    void consume_debitoFondosInsuficientes_propagaSinRegistrarNadaLocal() {
        Card card = debitCard();
        when(movementRepository.findByIdempotencyKey("key-d2")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(card));
        when(accountClient.withdraw("acc1", new BigDecimal("30.00"), "key-d2:withdrawal"))
                .thenReturn(Mono.error(new AccountDebitRejectedException(
                        HttpStatus.UNPROCESSABLE_ENTITY, "Saldo insuficiente")));

        StepVerifier.create(service.consume("card1", new MovementRequest(new BigDecimal("30.00")), "key-d2"))
                .expectError(AccountDebitRejectedException.class)
                .verify();

        verify(movementRepository, never()).save(any());
        verify(accountClient, never()).deposit(any(), any(), any());
    }

    @Test
    void consume_debitoFallaLocalTrasDebitar_compensaYDejaConstanciaParaRechazarReintento() {
        Card card = debitCard();
        when(movementRepository.findByIdempotencyKey("key-d3")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(card));
        when(accountClient.withdraw("acc1", new BigDecimal("30.00"), "key-d3:withdrawal"))
                .thenReturn(Mono.empty());
        when(movementRepository.save(any(Movement.class)))
                .thenReturn(Mono.error(new RuntimeException("mongo caido")));
        when(accountClient.deposit("acc1", new BigDecimal("30.00"), "key-d3:compensation"))
                .thenReturn(Mono.empty());
        when(movementCompensationRepository.save(any(MovementCompensation.class)))
                .thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(service.consume("card1", new MovementRequest(new BigDecimal("30.00")), "key-d3"))
                .expectError(RuntimeException.class)
                .verify();

        verify(accountClient).deposit("acc1", new BigDecimal("30.00"), "key-d3:compensation");
        verify(movementCompensationRepository).save(any(MovementCompensation.class));
    }

    @Test
    void consume_reintentoConClaveYaCompensada_fallaExplicito() {
        MovementCompensation existing = MovementCompensation.builder().id("comp1").cardId("card1")
                .amount(new BigDecimal("30.00")).timestamp(Instant.now())
                .idempotencyKey("key-d3").build();
        when(movementRepository.findByIdempotencyKey("key-d3")).thenReturn(Mono.empty());
        when(movementCompensationRepository.findByIdempotencyKey("key-d3"))
                .thenReturn(Mono.just(existing));

        StepVerifier.create(service.consume("card1", new MovementRequest(new BigDecimal("30.00")), "key-d3"))
                .expectError(InvalidBusinessRuleException.class)
                .verify();

        verify(cardRepository, never()).findById(any(String.class));
        verify(accountClient, never()).withdraw(any(), any(), any());
    }

    @Test
    void pay_tarjetaDeDebito_falla() {
        when(movementRepository.findByIdempotencyKey("key-d4")).thenReturn(Mono.empty());
        when(cardRepository.findById("card1")).thenReturn(Mono.just(debitCard()));

        StepVerifier.create(service.pay("card1", new MovementRequest(new BigDecimal("30.00")), "key-d4"))
                .expectError(InvalidBusinessRuleException.class)
                .verify();

        verify(accountClient, never()).withdraw(any(), any(), any());
    }

    // ---------- findMovements / findAll ----------

    @Test
    void findMovements_tarjetaExistente_retornaLista() {
        when(cardRepository.findById("card1")).thenReturn(Mono.just(creditCard("0.00")));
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
        when(cardRepository.findById("card1")).thenReturn(Mono.just(creditCard("0.00")));
        Movement m1 = Movement.builder().id("mv1").cardId("card1")
                .type(com.bootcamp.cardservice.model.MovementType.CONSUMPTION)
                .amount(BigDecimal.TEN).usedAmountAfter(BigDecimal.TEN).timestamp(Instant.now()).build();
        when(movementRepository.findByCardIdOrderByTimestampDesc("card1"))
                .thenReturn(reactor.core.publisher.Flux.just(m1));

        StepVerifier.create(service.findMovements("card1", null, null, 10))
                .expectNextCount(1)
                .verifyComplete();

        verify(movementRepository, never()).findByCardId(any());
    }

    @Test
    void findMovements_conRangoDeFechas_filtraPorIntervalo() {
        when(cardRepository.findById("card1")).thenReturn(Mono.just(creditCard("0.00")));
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

        verify(movementRepository, never()).findByCardId(any());
    }

    @Test
    void findAll_conCustomerId_filtraPorCliente() {
        when(cardRepository.findByCustomerId("cust1"))
                .thenReturn(reactor.core.publisher.Flux.just(creditCard("0.00")));

        StepVerifier.create(service.findAll("cust1"))
                .expectNextCount(1)
                .verifyComplete();

        verify(cardRepository, never()).findAll();
    }
}
