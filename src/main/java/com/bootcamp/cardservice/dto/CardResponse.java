package com.bootcamp.cardservice.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record CardResponse(
        String id,
        String customerId,
        BigDecimal creditLimit,
        BigDecimal usedAmount,
        BigDecimal availableCredit,
        Instant createdAt,
        Instant updatedAt) {
}
