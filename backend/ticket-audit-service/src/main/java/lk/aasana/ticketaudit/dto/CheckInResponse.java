package lk.aasana.ticketaudit.dto;

import lk.aasana.ticketaudit.entity.TicketStatus;

import java.time.Instant;
import java.util.UUID;

public record CheckInResponse(UUID ticketId, UUID eventId, String seatLabel, TicketStatus status, Instant checkedInAt) {
}
