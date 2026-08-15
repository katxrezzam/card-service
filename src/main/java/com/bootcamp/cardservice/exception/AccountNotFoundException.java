package com.bootcamp.cardservice.exception;

/** No existe una cuenta con el id dado en account-service, al validar el alta de una tarjeta de
 * debito. Mapea a HTTP 400 (dato de entrada invalido), mismo criterio que
 * CustomerNotFoundException. */
public class AccountNotFoundException extends RuntimeException {
    public AccountNotFoundException(String accountId) {
        super("No existe una cuenta con id " + accountId);
    }
}
