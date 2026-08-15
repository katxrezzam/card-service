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

/**
 * Marca que una compra con tarjeta de debito debito la cuenta asociada pero no pudo registrarse
 * localmente, y ya se compenso (se revirtio el debito) - D6/D7 cross-servicio, mismo patron que
 * PaymentCompensation en credit-service. Existe solo para poder rechazar de forma explicita un
 * reintento con la MISMA Idempotency-Key: sin este registro, el reintento encontraria el retiro
 * ya cacheado en account-service (idempotente por clave) y no volveria a debitar, pero SI
 * registraria el movimiento local de nuevo - una compra "gratis", sin plata detras.
 */
@Document(collection = "movement_compensations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MovementCompensation {

    @Id
    private String id;

    private String cardId;

    private BigDecimal amount;

    private Instant timestamp;

    @Indexed(unique = true)
    private String idempotencyKey;
}
