package com.bootcamp.cardservice.model;

import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Tarjeta, de credito o de debito (D8, Fase III unifica ambas bajo la misma coleccion/id: asi
 * report-service, que ya trata "la tarjeta" como concepto unico via GET /cards/{id}/movements,
 * sigue funcionando sin cambios). Persistida en la coleccion "cards" de carddb. Se llamaba
 * CreditCard antes de que existieran las tarjetas de debito.
 *
 * <p>CREDIT: {@link #creditLimit} fijo una vez creada (editable via update() solo si no tiene
 * movimientos); {@link #usedAmount} es lo consumido y no pagado, el disponible se deriva en el
 * DTO. Sin limite de tarjetas por cliente.
 *
 * <p>DEBIT: {@link #accountId} es la cuenta de account-service que financia las compras - no
 * tiene saldo propio ({@link #creditLimit}/{@link #usedAmount} quedan null), cada compra debita
 * la cuenta real en el momento. Sin limite de tarjetas por cuenta (D8, decidido con el usuario).
 */
@Document(collection = "cards")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Card {

    @Id
    private String id;

    private String customerId;

    private CardType cardType;

    private BigDecimal creditLimit;

    private BigDecimal usedAmount;

    private String accountId;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
