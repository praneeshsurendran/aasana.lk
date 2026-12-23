package lk.aasana.booking.mapper;

import lk.aasana.booking.dto.BookingResponse;
import lk.aasana.booking.entity.Booking;
import lk.aasana.booking.entity.BookingSeat;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface BookingMapper {
    BookingResponse toResponse(Booking booking);
    BookingResponse.Seat toSeat(BookingSeat seat);
}
