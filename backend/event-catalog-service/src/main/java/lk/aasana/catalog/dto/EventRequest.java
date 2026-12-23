package lk.aasana.catalog.dto;

import lk.aasana.catalog.entity.EventStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EventRequest(
        @NotNull UUID venueId,
        @NotBlank @Size(max = 200) String title,
        @Size(max = 5000) String description,
        @NotNull Instant eventDate,
        @NotNull EventStatus status,
        @NotNull @Size(max = 200) List<@NotNull @Valid TierRequest> ticketTiers) {
}
