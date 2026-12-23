package lk.aasana.ticketaudit.service;

import lk.aasana.common.events.BookingConfirmedEvent;
import lk.aasana.ticketaudit.consumer.BookingEventParser.BookingMessage;
import lk.aasana.ticketaudit.repository.AuditWriter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class TicketIssuanceService {
    private final JdbcTemplate jdbc;
    private final AuditWriter audit;

    public TicketIssuanceService(JdbcTemplate jdbc, AuditWriter audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional
    public boolean record(BookingMessage message) {
        int inserted = jdbc.update("""
                INSERT INTO processed_events (event_id) VALUES (?) ON CONFLICT (event_id) DO NOTHING
                """, message.messageId());
        if (inserted == 0) {
            return false;
        }
        if (message.confirmation() != null) {
            issue(message.confirmation());
        }
        audit.append(message.messageId(), message.type(), message.bookingId(), message.correlationId(), message.detail());
        return true;
    }

    private void issue(BookingConfirmedEvent event) {
        jdbc.batchUpdate("""
                INSERT INTO tickets (id, booking_id, event_id, attendee_id, seat_id, seat_label, ticket_code, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'ISSUED')
                ON CONFLICT (booking_id, seat_id) DO NOTHING
                """, event.seats().stream().map(seat -> new Object[] { UUID.randomUUID(), event.bookingId(),
                event.eventId(), event.attendeeId(), seat.seatId(), seat.seatLabel(), UUID.randomUUID() }).toList());
    }
}
