package com.bootcamp.cardservice.dto;

import com.bootcamp.cardservice.model.CardType;
import java.math.BigDecimal;
import java.time.Instant;

/** DTO de salida de una tarjeta. creditLimit/usedAmount/availableCredit quedan null para DEBIT
 * (no tiene saldo propio); accountId queda null para CREDIT. */
public record CardResponse(
        String id,
        String customerId,
        CardType cardType,
        BigDecimal creditLimit,
        BigDecimal usedAmount,
        BigDecimal availableCredit,
        String accountId,
        Instant createdAt,
        Instant updatedAt) {
}
