package com.bootcamp.cardservice.event;

import com.bootcamp.cardservice.model.CardType;
import java.time.Instant;

/**
 * Payload publicado al topic card.events. yanki-service (Entrega 2, D8 Fase III) lo consume
 * para mantener un modelo de lectura local de tarjetas de debito - necesita validar, al asociar
 * un monedero a una tarjeta, que la tarjeta exista, sea de tipo DEBIT y a que cuenta/cliente
 * pertenece, sin poder consultarlo por REST (microservicio nuevo).
 */
public record CardEvent(
        String cardId,
        CardType cardType,
        String customerId,
        String accountId,
        CardEventType eventType,
        Instant timestamp) {
}
