package lk.aasana.catalog.mapper;

import lk.aasana.catalog.dto.EventResponse;
import lk.aasana.catalog.dto.TierDto;
import lk.aasana.catalog.dto.VenueResponse;
import lk.aasana.catalog.entity.Event;
import lk.aasana.catalog.entity.TicketTier;
import lk.aasana.catalog.entity.Venue;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface CatalogMapper {
    EventResponse toResponse(Event event);

    VenueResponse toResponse(Venue venue);

    TierDto toDto(TicketTier tier);
}
