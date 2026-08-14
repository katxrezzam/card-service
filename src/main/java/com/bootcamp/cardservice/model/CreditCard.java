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
 * Tarjeta de credito. Persistida en la coleccion "cards" de carddb. Sin limite de tarjetas por
 * cliente (el enunciado no lo restringe, a diferencia de cuentas/creditos). {@link #creditLimit}
 * es fijo una vez creada la tarjeta (solo editable via update() si no hay movimientos, y en ese
 * caso no hay usedAmount que reajustar). {@link #usedAmount} es lo consumido y no pagado todavia;
 * el disponible se calcula como creditLimit - usedAmount (no se persiste, se deriva en el DTO).
 */
@Document(collection = "cards")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreditCard {

    @Id
    private String id;

    private String customerId;

    private BigDecimal creditLimit;

    private BigDecimal usedAmount;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;
}
