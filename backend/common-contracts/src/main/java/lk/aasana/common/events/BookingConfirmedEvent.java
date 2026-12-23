package lk.aasana.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Persist and reuse messageId when re-publishing so consumers can deduplicate deliveries. */
public record BookingConfirmedEvent(
        UUID messageId,
        UUID bookingId,
        UUID eventId,
        String attendeeId,
        List<Seat> seats,
        BigDecimal totalAmount,
        String correlationId,
        Instant occurredAt) {

    public BookingConfirmedEvent {
        seats = List.copyOf(seats);
    }

    public record Seat(UUID seatId, String seatLabel, BigDecimal unitPrice) {
    }
}
