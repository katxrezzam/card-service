package com.bootcamp.cardservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/** Subconjunto de GET /accounts/{id} de account-service que a card-service le interesa: validar
 * que la cuenta asociada a una tarjeta de debito exista y pertenezca al mismo cliente. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountInfo(String id, List<String> holders) {
}
