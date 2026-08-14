package com.bootcamp.cardservice.repository;

import com.bootcamp.cardservice.model.CreditCard;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;

public interface CardRepository extends ReactiveMongoRepository<CreditCard, String> {
}
