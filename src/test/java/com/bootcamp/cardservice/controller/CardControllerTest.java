package com.bootcamp.cardservice.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.bootcamp.cardservice.dto.CardRequest;
import com.bootcamp.cardservice.dto.CardResponse;
import com.bootcamp.cardservice.exception.CardNotFoundException;
import com.bootcamp.cardservice.exception.GlobalExceptionHandler;
import com.bootcamp.cardservice.model.CardType;
import com.bootcamp.cardservice.service.CardService;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

@WebFluxTest(controllers = CardController.class)
@Import(GlobalExceptionHandler.class)
class CardControllerTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private CardService cardService;

    private CardResponse sampleResponse() {
        return new CardResponse("card1", "cust1", CardType.CREDIT, new BigDecimal("500.00"),
                BigDecimal.ZERO, new BigDecimal("500.00"), null, Instant.now(), Instant.now());
    }

    @Test
    void post_requestValido_retorna201() {
        when(cardService.create(any(CardRequest.class))).thenReturn(Mono.just(sampleResponse()));

        webTestClient.post().uri("/cards")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new CardRequest("cust1", CardType.CREDIT, new BigDecimal("500.00"), null))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isEqualTo("card1");
    }

    @Test
    void get_inexistente_retorna404() {
        when(cardService.findById(eq("no-existe"))).thenReturn(Mono.error(new CardNotFoundException("no-existe")));

        webTestClient.get().uri("/cards/{id}", "no-existe")
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.correlationId").exists();
    }

    @Test
    void getAll_retorna200() {
        when(cardService.findAll(org.mockito.ArgumentMatchers.any()))
                .thenReturn(reactor.core.publisher.Flux.just(sampleResponse()));

        webTestClient.get().uri("/cards")
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(CardResponse.class)
                .hasSize(1);
    }

    @Test
    void rutaInexistente_retorna404NoQuinientos() {
        webTestClient.get().uri("/cards/")
                .exchange()
                .expectStatus().is4xxClientError();
    }

    @Test
    void existsForCustomer_conTarjeta_devuelveTrue() {
        when(cardService.hasCardForCustomer("cust1")).thenReturn(Mono.just(true));

        webTestClient.get().uri(uriBuilder -> uriBuilder.path("/cards/exists")
                        .queryParam("customerId", "cust1").build())
                .exchange()
                .expectStatus().isOk()
                .expectBody(Boolean.class)
                .isEqualTo(true);
    }
}
