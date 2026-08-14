package com.bootcamp.cardservice.dto;

import com.bootcamp.cardservice.model.CreditCard;
import java.math.BigDecimal;

public final class CardMapper {

    private CardMapper() {
    }

    public static CreditCard toEntity(CardRequest request) {
        return CreditCard.builder()
                .customerId(request.customerId())
                .creditLimit(request.creditLimit())
                .usedAmount(BigDecimal.ZERO)
                .build();
    }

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
