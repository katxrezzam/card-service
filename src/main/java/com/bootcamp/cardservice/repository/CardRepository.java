package com.bootcamp.cardservice.repository;

import com.bootcamp.cardservice.model.CreditCard;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;

/** Acceso reactivo a la coleccion de tarjetas de credito. */
public interface CardRepository extends ReactiveMongoRepository<CreditCard, String> {
}
