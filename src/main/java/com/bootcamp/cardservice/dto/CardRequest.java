package com.bootcamp.cardservice.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** DTO de entrada para el alta de una tarjeta de credito. */
public record CardRequest(
        @NotBlank(message = "customerId es obligatorio") String customerId,
        @NotNull(message = "creditLimit es obligatorio")
        @DecimalMin(value = "0.0", inclusive = false, message = "creditLimit debe ser mayor a 0")
        BigDecimal creditLimit) {
}
