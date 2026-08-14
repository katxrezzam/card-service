package com.bootcamp.cardservice.model;

import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** Consumo o pago de una tarjeta (D4: vive en card-service, no en un servicio de
 * movimientos aparte). */
@Document(collection = "movements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Movement {

    @Id
    private String id;

    private String cardId;

    private MovementType type;

    private BigDecimal amount;

    private BigDecimal usedAmountAfter;

    private Instant timestamp;

    @Indexed(unique = true)
    private String idempotencyKey;

    private String correlationId;
}
