package com.bootcamp.cardservice.exception;

public class InsufficientCreditException extends RuntimeException {
    public InsufficientCreditException(String cardId) {
        super("La tarjeta " + cardId + " no tiene credito disponible suficiente para este consumo");
    }
}
