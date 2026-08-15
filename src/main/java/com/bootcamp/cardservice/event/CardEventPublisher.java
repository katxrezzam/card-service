package com.bootcamp.cardservice.event;

import com.bootcamp.cardservice.model.Card;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publica a Kafka (topic card.events) tras crear/actualizar/eliminar una tarjeta. Efecto
 * secundario best-effort, no bloqueante y fuera del pipeline Reactor de la operacion principal -
 * mismo patron y mismo trade-off aceptado que CustomerEventPublisher en customer-service (no es
 * un Outbox transaccional; si el proceso muere entre el save() y el publish(), el evento se
 * pierde y el modelo de lectura de yanki-service queda desactualizado hasta la proxima
 * escritura sobre esa tarjeta - inconsistencia menor y recuperable, no perdida de integridad).
 */
@Component
public class CardEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(CardEventPublisher.class);
    static final String TOPIC = "card.events";

    private final KafkaTemplate<String, CardEvent> kafkaTemplate;

    public CardEventPublisher(KafkaTemplate<String, CardEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    /** La clave del mensaje es el cardId: garantiza que todos los eventos de una misma tarjeta
     * caigan en la misma particion y se procesen en orden (CREATED antes que UPDATED). */
    public void publish(Card card, CardEventType eventType) {
        CardEvent event = new CardEvent(
                card.getId(), card.getCardType(), card.getCustomerId(), card.getAccountId(),
                eventType, Instant.now());
        kafkaTemplate.send(TOPIC, card.getId(), event).whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("No se pudo publicar evento {} de la tarjeta {}",
                        eventType, card.getId(), ex);
            } else {
                log.info("Evento {} publicado para tarjeta {}", eventType, card.getId());
            }
        });
    }
}
