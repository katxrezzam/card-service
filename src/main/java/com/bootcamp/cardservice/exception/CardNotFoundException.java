package com.bootcamp.cardservice.exception;

/** No existe una tarjeta con el id indicado. */
public class CardNotFoundException extends RuntimeException {
    public CardNotFoundException(String id) {
        super("No existe una tarjeta con id " + id);
    }
}
