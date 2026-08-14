package com.bootcamp.cardservice.dto;

import com.bootcamp.cardservice.model.Movement;

/** Mapeo manual entidad Movement -&gt; DTO de salida. */
public final class MovementMapper {

    private MovementMapper() {
    }

    /** Convierte la entidad al DTO de salida. */
    public static MovementResponse toResponse(Movement movement) {
        return new MovementResponse(
                movement.getId(),
                movement.getCardId(),
                movement.getType(),
                movement.getAmount(),
                movement.getUsedAmountAfter(),
                movement.getTimestamp());
    }
}
