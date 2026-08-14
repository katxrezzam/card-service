package com.bootcamp.cardservice.repository;

import com.bootcamp.cardservice.model.Movement;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Acceso reactivo a la coleccion de movimientos (consumos y pagos de tarjetas). */
public interface MovementRepository extends ReactiveMongoRepository<Movement, String> {

    Flux<Movement> findByCardId(String cardId);

    Mono<Movement> findByIdempotencyKey(String idempotencyKey);

    /** Usado en update(): bloquear si la tarjeta ya tiene algun movimiento (consumo o pago),
     * aunque el usedAmount actual sea 0 (ej. se consumio y ya se pago todo). */
    Mono<Boolean> existsByCardId(String cardId);
}
