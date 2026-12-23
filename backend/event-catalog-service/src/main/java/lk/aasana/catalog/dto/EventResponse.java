package lk.aasana.catalog.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lk.aasana.catalog.entity.EventCategory;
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

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    public EventCategory getCategory() {
        return EventCategory.fromTitle(title);
    }

    public EventResponse {
        ticketTiers = List.copyOf(ticketTiers);
    }
}
