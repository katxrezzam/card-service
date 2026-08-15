package com.bootcamp.cardservice.exception;

/** account-service no respondio (caido, timeout, error 5xx, circuito abierto) al validar o
 * debitar la cuenta asociada a una tarjeta de debito. Mapea a HTTP 503. */
public class AccountServiceUnavailableException extends RuntimeException {
    public AccountServiceUnavailableException(String accountId, Throwable cause) {
        super("No se pudo validar/debitar la cuenta " + accountId + " contra account-service",
                cause);
    }
}
