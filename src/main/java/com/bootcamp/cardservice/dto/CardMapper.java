package com.bootcamp.cardservice.dto;

import com.bootcamp.cardservice.model.CreditCard;
import java.math.BigDecimal;

/** Mapeo manual entidad CreditCard &lt;-&gt; DTOs de entrada/salida. */
public final class CardMapper {

    private CardMapper() {
    }

    /** Convierte el request de alta a la entidad, con usedAmount en cero. */
    public static CreditCard toEntity(CardRequest request) {
        return CreditCard.builder()
                .customerId(request.customerId())
                .creditLimit(request.creditLimit())
                .usedAmount(BigDecimal.ZERO)
                .build();
    }

    /** Convierte la entidad al DTO de salida, calculando el credito disponible. */
    public static CardResponse toResponse(CreditCard card) {
        BigDecimal available = card.getCreditLimit().subtract(card.getUsedAmount());
        return new CardResponse(
                card.getId(),
                card.getCustomerId(),
                card.getCreditLimit(),
                card.getUsedAmount(),
                available,
                card.getCreatedAt(),
                card.getUpdatedAt());
    }
}
