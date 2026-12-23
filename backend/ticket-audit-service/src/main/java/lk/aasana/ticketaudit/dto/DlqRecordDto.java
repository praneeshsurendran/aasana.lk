package lk.aasana.ticketaudit.dto;

import com.fasterxml.jackson.databind.JsonNode;
import lk.aasana.ticketaudit.entity.DlqStatus;

import java.time.Instant;
import java.util.UUID;

public record DlqRecordDto(UUID id, String originalTopic, JsonNode payload, String errorReason, String correlationId,
                           DlqStatus status, Instant createdAt, Instant replayedAt) {
}
