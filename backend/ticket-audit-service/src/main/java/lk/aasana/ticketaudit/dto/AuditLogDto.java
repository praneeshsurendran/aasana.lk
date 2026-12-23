package lk.aasana.ticketaudit.dto;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record AuditLogDto(UUID id, UUID eventId, String eventType, UUID aggregateId, String correlationId,
                          JsonNode payload, Instant createdAt) {
}
