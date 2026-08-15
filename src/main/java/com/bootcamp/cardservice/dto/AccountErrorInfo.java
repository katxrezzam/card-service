package com.bootcamp.cardservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Subconjunto del ErrorResponse de account-service que a card-service le interesa: el
 * status/mensaje original se reenvia tal cual al llamador de POST /cards/{id}/consumptions
 * (fondos insuficientes, cuenta inexistente, limite de movimientos, etc). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountErrorInfo(int status, String message) {
}
