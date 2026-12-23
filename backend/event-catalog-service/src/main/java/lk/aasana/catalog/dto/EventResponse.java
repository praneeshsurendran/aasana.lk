package lk.aasana.catalog.dto;

import lk.aasana.catalog.entity.EventStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EventResponse(
        UUID id,
        VenueResponse venue,
        String title,
        String description,
        Instant eventDate,
        EventStatus status,
        String organizerId,
        Instant createdAt,
        List<TierDto> ticketTiers) {

    public EventResponse {
        ticketTiers = List.copyOf(ticketTiers);
    }
}
