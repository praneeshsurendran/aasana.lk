package lk.aasana.common.events;

import java.time.Instant;
import java.util.UUID;

public record SeatHeldEvent(
        UUID messageId,
        UUID holdId,
        UUID eventId,
        UUID seatId,
        String attendeeId,
        Instant expiresAt,
        String correlationId,
        Instant occurredAt) {
}
