package com.bootcamp.cardservice.exception;

import java.time.Instant;

/** Cuerpo estandar de error devuelto por {@code GlobalExceptionHandler}. */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String correlationId,
        String path) {
}
