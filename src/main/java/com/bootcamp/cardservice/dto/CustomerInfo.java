package com.bootcamp.cardservice.dto;

import com.bootcamp.cardservice.model.CustomerType;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Datos minimos del cliente que necesita card-service, obtenidos de customer-service. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerInfo(String id, CustomerType customerType) {
}
