package lk.aasana.catalog.dto;

import lk.aasana.catalog.entity.EventCategory;
import lk.aasana.catalog.entity.EventStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;
import java.util.UUID;

public record EventQuery(
        EventStatus status,
        EventCategory category,
        UUID venueId,
        @Size(max = 200) String search,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
        @Min(0) @Schema(defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(defaultValue = "20") Integer size) {

    public EventQuery {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
    }
}
