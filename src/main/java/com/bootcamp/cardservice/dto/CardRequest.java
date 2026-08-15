package com.bootcamp.cardservice.dto;

import com.bootcamp.cardservice.model.CardType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * DTO de entrada para el alta de una tarjeta. cardType determina que otros campos aplican:
 * CREDIT exige creditLimit (y no admite accountId); DEBIT exige accountId de una cuenta de
 * account-service que pertenezca al mismo cliente (y no admite creditLimit). La validacion
 * cruzada vive en el service, no aca - Bean Validation no expresa bien "obligatorio solo si...".
 */
public record CardRequest(
        @NotBlank(message = "customerId es obligatorio") String customerId,
        @NotNull(message = "cardType es obligatorio") CardType cardType,
        @DecimalMin(value = "0.0", inclusive = false, message = "creditLimit debe ser mayor a 0")
        BigDecimal creditLimit,
        String accountId) {
}
