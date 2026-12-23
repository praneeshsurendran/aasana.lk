package lk.aasana.inventory.dto;

import lk.aasana.inventory.entity.SeatStatus;

import java.math.BigDecimal;
import java.util.UUID;

public record SeatDto(UUID id, UUID eventId, String sectionCode, String rowLabel, int seatNumber,
                      BigDecimal price, SeatStatus status) {
}
