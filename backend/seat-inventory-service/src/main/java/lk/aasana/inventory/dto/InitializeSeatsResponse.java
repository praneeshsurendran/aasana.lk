package lk.aasana.inventory.dto;

import java.util.UUID;

public record InitializeSeatsResponse(UUID eventId, int addedSeats) {
}
