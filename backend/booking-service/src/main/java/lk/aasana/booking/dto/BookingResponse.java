package lk.aasana.booking.dto;

import lk.aasana.booking.entity.BookingStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BookingResponse(UUID id, String attendeeId, UUID eventId, BookingStatus status, BigDecimal totalAmount,
                              Instant createdAt, String failureCode, List<Seat> seats) {
    public BookingResponse {
        seats = List.copyOf(seats);
    }

    public record Seat(UUID seatId, String seatLabel, BigDecimal unitPrice) {
    }
}
