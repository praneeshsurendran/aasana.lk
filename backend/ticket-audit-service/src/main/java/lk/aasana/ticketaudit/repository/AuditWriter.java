package lk.aasana.ticketaudit.repository;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Repository
public class AuditWriter {
    private final JdbcTemplate jdbc;

    public AuditWriter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(UUID eventId, String eventType, UUID aggregateId, String correlationId, JsonNode payload) {
        jdbc.update("""
                INSERT INTO audit_logs (id, event_id, event_type, aggregate_id, correlation_id, payload)
                VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb))
                """, UUID.randomUUID(), eventId, eventType, aggregateId, correlationId, payload.toString());
    }
}
