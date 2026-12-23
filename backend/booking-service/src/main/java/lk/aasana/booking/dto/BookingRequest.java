package lk.aasana.booking.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record BookingRequest(@NotNull UUID eventId, @NotNull @Size(min = 1, max = 10) List<@NotNull UUID> seatIds) {
}
