package lk.aasana.ticketaudit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.common.exception.DomainExceptions.ConflictException;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import lk.aasana.ticketaudit.dto.CheckInResponse;
import lk.aasana.ticketaudit.entity.TicketStatus;
import lk.aasana.ticketaudit.repository.AuditWriter;
import lk.aasana.ticketaudit.repository.TicketRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class GateCheckInService {
    private final JdbcTemplate jdbc;
    private final TicketRepository tickets;
    private final AuditWriter audit;
    private final ObjectMapper json;

    public GateCheckInService(JdbcTemplate jdbc, TicketRepository tickets, AuditWriter audit, ObjectMapper json) {
        this.jdbc = jdbc;
        this.tickets = tickets;
        this.audit = audit;
        this.json = json;
    }

    @Transactional
    public CheckInResponse checkIn(UUID ticketCode, String staffId, String correlationId) {
        var updated = jdbc.query("""
                UPDATE tickets SET status = 'CHECKED_IN', checked_in_at = now()
                WHERE ticket_code = ? AND status = 'ISSUED'
                RETURNING id, event_id, seat_label, checked_in_at
                """, (row, index) -> new CheckInResponse(row.getObject("id", UUID.class),
                row.getObject("event_id", UUID.class), row.getString("seat_label"), TicketStatus.CHECKED_IN,
                row.getObject("checked_in_at", OffsetDateTime.class).toInstant()), ticketCode);
        if (updated.isEmpty()) {
            var current = tickets.findByTicketCode(ticketCode)
                    .orElseThrow(() -> new ResourceNotFoundException("Ticket was not found."));
            throw new ConflictException(current.getStatus() == TicketStatus.CHECKED_IN
                    ? "This ticket has already been checked in." : "This ticket cannot be checked in.");
        }

        CheckInResponse response = updated.getFirst();
        var payload = json.createObjectNode().put("staffId", staffId).put("eventId", response.eventId().toString())
                .put("checkedInAt", response.checkedInAt().toString());
        audit.append(UUID.randomUUID(), "TicketCheckedIn", response.ticketId(), correlationId, payload);
        return response;
    }
}
