package com.bootcamp.cardservice.repository;

import com.bootcamp.cardservice.model.MovementCompensation;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import reactor.core.publisher.Mono;

/** Repositorio reactivo de {@link MovementCompensation}. */
public interface MovementCompensationRepository
        extends ReactiveMongoRepository<MovementCompensation, String> {

    Mono<MovementCompensation> findByIdempotencyKey(String idempotencyKey);
}
