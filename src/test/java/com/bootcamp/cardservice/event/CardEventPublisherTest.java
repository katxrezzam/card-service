package com.bootcamp.cardservice.event;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bootcamp.cardservice.model.Card;
import com.bootcamp.cardservice.model.CardType;
import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class CardEventPublisherTest {

    @Mock
    private KafkaTemplate<String, CardEvent> kafkaTemplate;

    private CardEventPublisher publisher;

    private Card card() {
        return Card.builder().id("card1").customerId("cust1").cardType(CardType.CREDIT)
                .creditLimit(new BigDecimal("500.00")).usedAmount(BigDecimal.ZERO).build();
    }

    @Test
    void publish_envuelveElEventoConLaClaveDeLaTarjeta() {
        publisher = new CardEventPublisher(kafkaTemplate);
        when(kafkaTemplate.send(eq(CardEventPublisher.TOPIC), eq("card1"), any()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        publisher.publish(card(), CardEventType.CREATED);

        verify(kafkaTemplate).send(eq(CardEventPublisher.TOPIC), eq("card1"), any());
    }

    @Test
    void publish_siKafkaFalla_noPropagaLaExcepcion() {
        publisher = new CardEventPublisher(kafkaTemplate);
        CompletableFuture<SendResult<String, CardEvent>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new RuntimeException("kafka caido"));
        when(kafkaTemplate.send(eq(CardEventPublisher.TOPIC), eq("card1"), any()))
                .thenReturn(failed);

        // no debe tirar: publish() es best-effort, un Kafka caido no puede tumbar la operacion
        // de negocio que lo dispara (ver comentario de la clase).
        publisher.publish(card(), CardEventType.CREATED);
    }
}
