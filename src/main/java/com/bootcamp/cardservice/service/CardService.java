package com.bootcamp.cardservice.service;

import com.bootcamp.cardservice.dto.CardRequest;
import com.bootcamp.cardservice.dto.CardResponse;
import com.bootcamp.cardservice.dto.CardUpdateRequest;
import com.bootcamp.cardservice.dto.MovementRequest;
import com.bootcamp.cardservice.dto.MovementResponse;
import java.time.Instant;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Casos de uso de negocio sobre tarjetas de credito: CRUD + consumos y pagos. */
public interface CardService {

    Mono<CardResponse> create(CardRequest request);

    /** customerId es opcional: si viene, filtra a las tarjetas de ese cliente (usado por
     * report-service); si es null, se comporta como antes (todas las tarjetas). */
    Flux<CardResponse> findAll(String customerId);

    Mono<CardResponse> findById(String id);

    Mono<CardResponse> update(String id, CardUpdateRequest request);

    Mono<Void> delete(String id);

    /**
     * from/to y limit son opcionales y mutuamente excluyentes en el uso tipico (los usa
     * report-service para sus dos reportes distintos): con from/to se filtra por intervalo
     * (reporte general); con limit se devuelven los ultimos N ordenados por fecha descendente
     * (reporte de ultimos movimientos). Sin ninguno, se comporta como antes (todo el historial).
     */
    Flux<MovementResponse> findMovements(String cardId, Instant from, Instant to, Integer limit);

    Mono<MovementResponse> consume(String cardId, MovementRequest request, String idempotencyKey);

    Mono<MovementResponse> pay(String cardId, MovementRequest request, String idempotencyKey);

    /** true si el cliente tiene al menos una tarjeta de credito con el banco. Lo consume
     * account-service para el requisito de los perfiles VIP/PYME (D8/D5). */
    Mono<Boolean> hasCardForCustomer(String customerId);
}
