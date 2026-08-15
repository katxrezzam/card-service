package com.bootcamp.cardservice.exception;

import com.bootcamp.cardservice.config.CorrelationIdWebFilter;
import java.time.Instant;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebExchange;

/** Traduce las excepciones de negocio y de infraestructura a {@link ErrorResponse} con el
 * status HTTP correcto, agregando el correlation id de la request para trazabilidad. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Tarjeta inexistente: 404. */
    @ExceptionHandler(CardNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleCardNotFound(
            CardNotFoundException ex, ServerWebExchange exchange) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), exchange);
    }

    /** Cliente inexistente en customer-service: 400 (dato de entrada invalido). */
    @ExceptionHandler(CustomerNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleCustomerNotFound(
            CustomerNotFoundException ex, ServerWebExchange exchange) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), exchange);
    }

    /** customer-service no disponible (circuito abierto/timeout/error tecnico): 503. */
    @ExceptionHandler(CustomerServiceUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleCustomerServiceUnavailable(
            CustomerServiceUnavailableException ex, ServerWebExchange exchange) {
        log.error("customer-service no disponible, correlationId={}", correlationId(exchange), ex);
        return build(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), exchange);
    }

    /** credit-service no disponible (circuito abierto/timeout/error tecnico): 503. */
    @ExceptionHandler(CreditServiceUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleCreditServiceUnavailable(
            CreditServiceUnavailableException ex, ServerWebExchange exchange) {
        log.error("credit-service no disponible, correlationId={}", correlationId(exchange), ex);
        return build(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), exchange);
    }

    /** Cuenta inexistente en account-service al validar una tarjeta de debito: 400 (dato de
     * entrada invalido). */
    @ExceptionHandler(AccountNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleAccountNotFound(
            AccountNotFoundException ex, ServerWebExchange exchange) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), exchange);
    }

    /** account-service no disponible (circuito abierto/timeout/error tecnico): 503. */
    @ExceptionHandler(AccountServiceUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleAccountServiceUnavailable(
            AccountServiceUnavailableException ex, ServerWebExchange exchange) {
        log.error("account-service no disponible, correlationId={}", correlationId(exchange), ex);
        return build(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), exchange);
    }

    /** account-service rechazo el debito/deposito con un error de negocio propio (fondos
     * insuficientes, cuenta inexistente, etc): se respeta el status original. */
    @ExceptionHandler(AccountDebitRejectedException.class)
    public ResponseEntity<ErrorResponse> handleAccountDebitRejected(
            AccountDebitRejectedException ex, ServerWebExchange exchange) {
        return build(ex.getStatus(), ex.getMessage(), exchange);
    }

    /** Violacion de una regla de negocio (D8): 400. */
    @ExceptionHandler(InvalidBusinessRuleException.class)
    public ResponseEntity<ErrorResponse> handleInvalidRule(
            InvalidBusinessRuleException ex, ServerWebExchange exchange) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), exchange);
    }

    /** Consumo por encima del credito disponible: 422 (entidad valida pero no procesable). */
    @ExceptionHandler(InsufficientCreditException.class)
    public ResponseEntity<ErrorResponse> handleInsufficientCredit(
            InsufficientCreditException ex, ServerWebExchange exchange) {
        return build(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), exchange);
    }

    /** Errores de validacion de {@code @Valid} sobre el body: 400 con detalle por campo. */
    @ExceptionHandler(WebExchangeBindException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            WebExchangeBindException ex, ServerWebExchange exchange) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return build(HttpStatus.BAD_REQUEST, message, exchange);
    }

    /** Ver CONVENTIONS.md: excepciones de Spring que ya traen su propio status (ej.
     * NoResourceFoundException) deben respetarlo, no caer siempre en el 500 generico de abajo. */
    @ExceptionHandler(ErrorResponseException.class)
    public ResponseEntity<ErrorResponse> handleErrorResponseException(
            ErrorResponseException ex, ServerWebExchange exchange) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        return build(status, ex.getMessage(), exchange);
    }

    /** Cualquier otra excepcion no anticipada: 500, con stacktrace en el log para diagnostico. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(
            Exception ex, ServerWebExchange exchange) {
        log.error("Error no controlado, correlationId={}", correlationId(exchange), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrio un error inesperado", exchange);
    }

    private ResponseEntity<ErrorResponse> build(
            HttpStatus status, String message, ServerWebExchange exchange) {
        ErrorResponse body = new ErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                correlationId(exchange),
                exchange.getRequest().getPath().value());
        return ResponseEntity.status(status).body(body);
    }

    private String correlationId(ServerWebExchange exchange) {
        Object value = exchange.getAttribute(CorrelationIdWebFilter.CORRELATION_ID_ATTRIBUTE);
        return value != null ? value.toString() : "unknown";
    }
}
