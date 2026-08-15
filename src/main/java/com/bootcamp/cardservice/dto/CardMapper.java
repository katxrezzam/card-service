package com.bootcamp.cardservice.dto;

import com.bootcamp.cardservice.model.Card;
import com.bootcamp.cardservice.model.CardType;
import java.math.BigDecimal;

/** Mapeo manual entidad Card &lt;-&gt; DTOs de entrada/salida. */
public final class CardMapper {

    private CardMapper() {
    }

    /** Convierte el request de alta a la entidad. CREDIT arranca con usedAmount en cero; DEBIT
     * no tiene saldo propio (usedAmount queda null, lo financia la cuenta asociada). */
    public static Card toEntity(CardRequest request) {
        return Card.builder()
                .customerId(request.customerId())
                .cardType(request.cardType())
                .creditLimit(request.creditLimit())
                .usedAmount(request.cardType() == CardType.CREDIT ? BigDecimal.ZERO : null)
                .accountId(request.accountId())
                .build();
    }

    /** Convierte la entidad al DTO de salida. availableCredit solo tiene sentido para CREDIT. */
    public static CardResponse toResponse(Card card) {
        BigDecimal available = card.getCardType() == CardType.CREDIT
                ? card.getCreditLimit().subtract(card.getUsedAmount())
                : null;
        return new CardResponse(
                card.getId(),
                card.getCustomerId(),
                card.getCardType(),
                card.getCreditLimit(),
                card.getUsedAmount(),
                available,
                card.getAccountId(),
                card.getCreatedAt(),
                card.getUpdatedAt());
    }
}
