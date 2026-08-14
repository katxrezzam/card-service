package com.bootcamp.cardservice.controller;

import com.bootcamp.cardservice.dto.CardRequest;
import com.bootcamp.cardservice.dto.CardResponse;
import com.bootcamp.cardservice.dto.CardUpdateRequest;
import com.bootcamp.cardservice.dto.MovementRequest;
import com.bootcamp.cardservice.dto.MovementResponse;
import com.bootcamp.cardservice.service.CardService;
import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Endpoints REST de tarjetas de credito: CRUD, consumos y pagos. */
@RestController
@RequestMapping("/cards")
public class CardController {

    private final CardService cardService;

    public CardController(CardService cardService) {
        this.cardService = cardService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<CardResponse> create(@Valid @RequestBody CardRequest request) {
        return cardService.create(request);
    }

    @GetMapping
    public Flux<CardResponse> findAll(
            @RequestParam(required = false) String customerId) {
        return cardService.findAll(customerId);
    }

    @GetMapping("/{id}")
    public Mono<CardResponse> findById(@PathVariable String id) {
        return cardService.findById(id);
    }

    /** Consumido por account-service para el requisito de tarjeta de credito de los perfiles
     * VIP/PYME (D8/D5). Mapeo literal antes del path variable /{id}, asi que Spring lo resuelve
     * por especificidad y no colisiona. */
    @GetMapping("/exists")
    public Mono<Boolean> existsForCustomer(@RequestParam String customerId) {
        return cardService.hasCardForCustomer(customerId);
    }

    @PutMapping("/{id}")
    public Mono<CardResponse> update(
            @PathVariable String id, @Valid @RequestBody CardUpdateRequest request) {
        return cardService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> delete(@PathVariable String id) {
        return cardService.delete(id);
    }

    @GetMapping("/{id}/movements")
    public Flux<MovementResponse> findMovements(
            @PathVariable String id,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) Integer limit) {
        return cardService.findMovements(id, from, to, limit);
    }

    @PostMapping("/{id}/consumptions")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<MovementResponse> consume(
            @PathVariable String id,
            @Valid @RequestBody MovementRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return cardService.consume(id, request, idempotencyKey);
    }

    @PostMapping("/{id}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<MovementResponse> pay(
            @PathVariable String id,
            @Valid @RequestBody MovementRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return cardService.pay(id, request, idempotencyKey);
    }
}
