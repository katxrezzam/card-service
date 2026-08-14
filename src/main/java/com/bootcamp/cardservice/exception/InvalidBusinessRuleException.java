package com.bootcamp.cardservice.exception;

/** Violacion de una regla de negocio (D8) al crear, actualizar o mover una tarjeta. */
public class InvalidBusinessRuleException extends RuntimeException {
    public InvalidBusinessRuleException(String message) {
        super(message);
    }
}
