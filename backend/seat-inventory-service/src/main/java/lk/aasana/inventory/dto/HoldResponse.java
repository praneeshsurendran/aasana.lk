package lk.aasana.inventory.dto;

import lk.aasana.inventory.entity.HoldStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record HoldResponse(UUID holdId, UUID eventId, UUID seatId, String seatLabel, BigDecimal unitPrice,
                           Instant expiresAt, HoldStatus status) {
}
