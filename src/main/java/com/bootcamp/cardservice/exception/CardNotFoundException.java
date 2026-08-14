package com.bootcamp.cardservice.exception;

public class CardNotFoundException extends RuntimeException {
    public CardNotFoundException(String id) {
        super("No existe una tarjeta con id " + id);
    }
}
