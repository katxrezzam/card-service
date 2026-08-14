package com.bootcamp.cardservice.dto;

import com.bootcamp.cardservice.model.MovementType;
import java.math.BigDecimal;
import java.time.Instant;

/** DTO de salida de un consumo o pago de tarjeta. */
public record MovementResponse(
        String id,
        String cardId,
        MovementType type,
        BigDecimal amount,
        BigDecimal usedAmountAfter,
        Instant timestamp) {
}
