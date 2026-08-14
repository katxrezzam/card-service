package com.bootcamp.cardservice.dto;

import com.bootcamp.cardservice.model.CustomerType;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerInfo(String id, CustomerType customerType) {
}
