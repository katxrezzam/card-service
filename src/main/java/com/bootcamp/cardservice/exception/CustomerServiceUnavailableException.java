package com.bootcamp.cardservice.exception;

public class CustomerServiceUnavailableException extends RuntimeException {
    public CustomerServiceUnavailableException(String customerId, Throwable cause) {
        super("No se pudo validar el cliente " + customerId + " contra customer-service", cause);
    }
}
