package com.bootcamp.cardservice.client;

import com.bootcamp.cardservice.dto.AccountErrorInfo;
import com.bootcamp.cardservice.dto.AccountInfo;
import com.bootcamp.cardservice.dto.AccountMovementRequest;
import com.bootcamp.cardservice.exception.AccountDebitRejectedException;
import com.bootcamp.cardservice.exception.AccountNotFoundException;
import com.bootcamp.cardservice.exception.AccountServiceUnavailableException;
import java.math.BigDecimal;
import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.ReactiveCircuitBreakerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * Cliente REST hacia account-service, protegido con circuit breaker + timeout de 2s (mismo
 * patron que CustomerClient/CreditClient). getAccount() valida el alta de una tarjeta de debito
 * (la cuenta existe y pertenece al mismo cliente); withdraw()/deposit() debitan/compensan la
 * cuenta en cada compra con debito (D8, Fase III) - reutilizan tal cual los endpoints publicos
 * de account-service, asi la compra hereda todas sus reglas (fondos, limite de movimientos, dia
 * de plazo fijo) sin duplicarlas. Mismo patron ya usado en credit-service para pagos de
 * terceros.
 */
@Component
public class AccountClient {

    private static final String CIRCUIT_BREAKER_ID = "account-service";

    private final WebClient webClient;
    private final ReactiveCircuitBreaker circuitBreaker;

    public AccountClient(
            WebClient accountServiceWebClient,
            ReactiveCircuitBreakerFactory circuitBreakerFactory) {
        this.webClient = accountServiceWebClient;
        this.circuitBreaker = circuitBreakerFactory.create(CIRCUIT_BREAKER_ID);
    }

    /** Trae la cuenta por id. Emite AccountNotFoundException (404) o
     * AccountServiceUnavailableException (circuito abierto/timeout/otro error). */
    public Mono<AccountInfo> getAccount(String accountId) {
        Mono<AccountInfo> call = webClient.get()
                .uri("/accounts/{id}", accountId)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError,
                        response -> Mono.error(new AccountNotFoundException(accountId)))
                .bodyToMono(AccountInfo.class);

        return circuitBreaker.run(call, throwable -> mapGetFallback(accountId, throwable));
    }

    /** Debita amount de accountId (compra con tarjeta de debito). Emite
     * AccountDebitRejectedException (con el status/mensaje originales de account-service) o
     * AccountServiceUnavailableException. */
    public Mono<Void> withdraw(String accountId, BigDecimal amount, String idempotencyKey) {
        return executeMovement(accountId, "withdrawals", amount, idempotencyKey);
    }

    /** Acredita amount a accountId - se usa solo para compensar un debito ya aplicado. */
    public Mono<Void> deposit(String accountId, BigDecimal amount, String idempotencyKey) {
        return executeMovement(accountId, "deposits", amount, idempotencyKey);
    }

    private Mono<Void> executeMovement(
            String accountId, String operation, BigDecimal amount, String idempotencyKey) {
        Mono<Void> call = webClient.post()
                .uri("/accounts/{id}/{operation}", accountId, operation)
                .header("Idempotency-Key", idempotencyKey)
                .bodyValue(new AccountMovementRequest(amount))
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, response -> response
                        .bodyToMono(AccountErrorInfo.class)
                        .flatMap(error -> Mono.error(new AccountDebitRejectedException(
                                HttpStatus.valueOf(error.status()), error.message()))))
                .toBodilessEntity()
                .then();

        return circuitBreaker.run(call, throwable -> mapMovementFallback(accountId, throwable));
    }

    private Mono<AccountInfo> mapGetFallback(String accountId, Throwable throwable) {
        if (throwable instanceof AccountNotFoundException) {
            return Mono.error(throwable);
        }
        return Mono.error(new AccountServiceUnavailableException(accountId, throwable));
    }

    private Mono<Void> mapMovementFallback(String accountId, Throwable throwable) {
        if (throwable instanceof AccountDebitRejectedException) {
            return Mono.error(throwable);
        }
        return Mono.error(new AccountServiceUnavailableException(accountId, throwable));
    }
}
