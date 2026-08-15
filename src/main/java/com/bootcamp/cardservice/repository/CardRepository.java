package com.bootcamp.cardservice.repository;

import com.bootcamp.cardservice.model.Card;
import com.bootcamp.cardservice.model.CardType;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import reactor.core.publisher.Flux;

/** Acceso reactivo a la coleccion de tarjetas (credito y debito). */
public interface CardRepository extends ReactiveMongoRepository<Card, String> {

    Flux<Card> findByCustomerId(String customerId);

    /** Usado por account-service (via CardController) para validar el requisito de tarjeta de
     * CREDITO de los perfiles VIP/PYME (D8/D5) - una tarjeta de debito no cuenta para ese
     * requisito. */
    Flux<Card> findByCustomerIdAndCardType(String customerId, CardType cardType);
}
