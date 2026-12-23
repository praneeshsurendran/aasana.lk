package lk.aasana.common.events;

import java.time.Instant;
import java.util.UUID;

public record BookingFailedEvent(
        UUID messageId,
        UUID bookingId,
        UUID eventId,
        String attendeeId,
        String failureCode,
        String correlationId,
        Instant occurredAt) {
}
