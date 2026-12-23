package lk.aasana.ticketaudit.dto;

import lk.aasana.ticketaudit.entity.TicketStatus;

import java.time.Instant;
import java.util.UUID;

public record TicketDto(UUID id, UUID bookingId, UUID eventId, UUID seatId, String seatLabel, UUID ticketCode,
                        TicketStatus status, Instant createdAt, Instant checkedInAt, String qrCodeUrl) {
}
