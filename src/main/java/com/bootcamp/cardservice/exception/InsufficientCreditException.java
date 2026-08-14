package com.bootcamp.cardservice.exception;

/** El consumo solicitado supera el credito disponible de la tarjeta. */
public class InsufficientCreditException extends RuntimeException {
    public InsufficientCreditException(String cardId) {
        super("La tarjeta " + cardId + " no tiene credito disponible suficiente para este consumo");
    }
}
