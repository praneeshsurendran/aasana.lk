package lk.aasana.ticketaudit.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dlq_records")
public class DlqRecord {
    @Id
    private UUID id;
    private String sqsMessageId;
    private String originalTopic;
    @JdbcTypeCode(SqlTypes.JSON)
    private JsonNode payload;
    private String errorReason;
    private String correlationId;
    @Enumerated(EnumType.STRING)
    private DlqStatus status;
    private Instant createdAt;
    private Instant replayedAt;

    protected DlqRecord() {
    }

    public UUID getId() {
        return id;
    }

    public String getSqsMessageId() {
        return sqsMessageId;
    }

    public String getOriginalTopic() {
        return originalTopic;
    }

    public JsonNode getPayload() {
        return payload;
    }

    public String getErrorReason() {
        return errorReason;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public DlqStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReplayedAt() {
        return replayedAt;
    }
}
