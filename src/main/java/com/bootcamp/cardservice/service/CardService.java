package com.bootcamp.cardservice.service;

import com.bootcamp.cardservice.dto.CardRequest;
import com.bootcamp.cardservice.dto.CardResponse;
import com.bootcamp.cardservice.dto.CardUpdateRequest;
import com.bootcamp.cardservice.dto.MovementRequest;
import com.bootcamp.cardservice.dto.MovementResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Casos de uso de negocio sobre tarjetas de credito: CRUD + consumos y pagos. */
public interface CardService {

    Mono<CardResponse> create(CardRequest request);

    Flux<CardResponse> findAll();

    Mono<CardResponse> findById(String id);

    Mono<CardResponse> update(String id, CardUpdateRequest request);

    Mono<Void> delete(String id);

    Flux<MovementResponse> findMovements(String cardId);

    Mono<MovementResponse> consume(String cardId, MovementRequest request, String idempotencyKey);

    Mono<MovementResponse> pay(String cardId, MovementRequest request, String idempotencyKey);

    /** true si el cliente tiene al menos una tarjeta de credito con el banco. Lo consume
     * account-service para el requisito de los perfiles VIP/PYME (D8/D5). */
    Mono<Boolean> hasCardForCustomer(String customerId);
}
