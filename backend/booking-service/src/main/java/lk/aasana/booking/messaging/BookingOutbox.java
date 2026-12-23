package lk.aasana.booking.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.booking.messaging.BookingEventPublisher.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Component
public class BookingOutbox {
    private static final Logger LOGGER = LoggerFactory.getLogger(BookingOutbox.class);
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final BookingEventPublisher publisher;

    public BookingOutbox(JdbcTemplate jdbc, ObjectMapper json, BookingEventPublisher publisher) {
        this.jdbc = jdbc;
        this.json = json;
        this.publisher = publisher;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(UUID messageId, UUID bookingId, String correlationId, Instant occurredAt, Object event) {
        try {
            OffsetDateTime created = occurredAt.atOffset(ZoneOffset.UTC);
            jdbc.update("""
                    INSERT INTO booking_outbox (id, booking_id, event_type, correlation_id, payload, created_at, next_attempt_at)
                    VALUES (?, ?, ?, ?, CAST(? AS jsonb), ?, ?)
                    """, messageId, bookingId, event.getClass().getSimpleName(), correlationId,
                    json.writeValueAsString(event), created, created);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot encode booking event " + messageId, exception);
        }
    }

    @Transactional
    public boolean publishNext() {
        var ready = jdbc.query("""
                SELECT id, event_type, correlation_id, payload, created_at, attempts
                FROM booking_outbox WHERE published_at IS NULL AND next_attempt_at <= now()
                ORDER BY next_attempt_at, created_at LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (row, index) -> new Message(row.getObject("id", UUID.class), row.getString("event_type"),
                row.getString("correlation_id"), row.getString("payload"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(), row.getInt("attempts")));
        if (ready.isEmpty()) {
            return false;
        }
        Message message = ready.getFirst();
        try {
            publisher.publish(message);
        } catch (RuntimeException exception) {
            int backoff = Math.min(300, 1 << Math.min(message.attempts() + 1, 9));
            jdbc.update("""
                    UPDATE booking_outbox SET attempts = attempts + 1, next_attempt_at = now() + (? * interval '1 second')
                    WHERE id = ?
                    """, backoff, message.id());
            LOGGER.warn("Could not publish booking event {}, retrying in {}s ({})",
                    message.id(), backoff, exception.getClass().getSimpleName());
            return true;
        }
        jdbc.update("UPDATE booking_outbox SET published_at = now(), attempts = attempts + 1 WHERE id = ?", message.id());
        return true;
    }
}
