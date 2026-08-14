package com.bootcamp.cardservice.repository;

import com.bootcamp.cardservice.model.CreditCard;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import reactor.core.publisher.Flux;

/** Acceso reactivo a la coleccion de tarjetas de credito. */
public interface CardRepository extends ReactiveMongoRepository<CreditCard, String> {

    /** Usado por account-service (via CardController) para validar el requisito de tarjeta de
     * credito de los perfiles VIP/PYME (D8/D5). */
    Flux<CreditCard> findByCustomerId(String customerId);
}
