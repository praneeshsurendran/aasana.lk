package lk.aasana.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record SeatHoldRequest(
        @NotNull UUID eventId,
        @NotNull UUID seatId,
        @NotNull @Schema(description = "Client-generated UUID. Reuse it to retry the same hold and to confirm or release it.")
        UUID holdId) {
}
