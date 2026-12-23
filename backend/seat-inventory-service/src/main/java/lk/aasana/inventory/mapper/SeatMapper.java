package lk.aasana.inventory.mapper;

import lk.aasana.inventory.dto.HoldResponse;
import lk.aasana.inventory.dto.SeatDto;
import lk.aasana.inventory.entity.SeatHold;
import lk.aasana.inventory.repository.SeatRepository.SeatAvailability;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface SeatMapper {
    SeatDto toDto(SeatAvailability seat);

    @Mapping(target = "holdId", source = "id")
    @Mapping(target = "eventId", source = "seat.eventId")
    @Mapping(target = "seatId", source = "seat.id")
    @Mapping(target = "seatLabel", source = "seat.label")
    @Mapping(target = "unitPrice", source = "seat.price")
    HoldResponse toResponse(SeatHold hold);
}
