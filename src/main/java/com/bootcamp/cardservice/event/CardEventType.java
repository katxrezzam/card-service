package com.bootcamp.cardservice.event;

/** Tipo de evento de tarjeta publicado a Kafka (topic card.events). */
public enum CardEventType {
    CREATED,
    UPDATED,
    DELETED
}
