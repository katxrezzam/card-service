package com.bootcamp.cardservice.dto;

import com.bootcamp.cardservice.model.Movement;

public final class MovementMapper {

    private MovementMapper() {
    }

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
