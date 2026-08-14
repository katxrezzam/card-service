package com.bootcamp.cardservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Solo permite corregir creditLimit, y solo si la tarjeta todavia no tiene ningun movimiento. */
public record CardUpdateRequest(
        @NotNull(message = "creditLimit es obligatorio")
        @DecimalMin(value = "0.0", inclusive = false, message = "creditLimit debe ser mayor a 0")
        BigDecimal creditLimit) {
}
