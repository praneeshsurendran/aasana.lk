package lk.aasana.booking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record BookingRequest(
        @NotNull UUID eventId,
        @NotNull @Size(min = 1, max = 10) List<@NotNull UUID> seatIds,
        @Size(min = 1, max = 10) List<@NotNull @Valid HeldSeat> holds) {

    public BookingRequest(UUID eventId, List<UUID> seatIds) {
        this(eventId, seatIds, null);
    }

    public record HeldSeat(@NotNull UUID seatId, @NotNull UUID holdId) {
    }
}
