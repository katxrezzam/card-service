package com.bootcamp.cardservice.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** DTO de salida de una tarjeta de credito. */
public record CardResponse(
        String id,
        String customerId,
        BigDecimal creditLimit,
        BigDecimal usedAmount,
        BigDecimal availableCredit,
        Instant createdAt,
        Instant updatedAt) {
}
