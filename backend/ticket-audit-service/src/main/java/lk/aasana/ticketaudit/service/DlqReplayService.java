package lk.aasana.ticketaudit.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import lk.aasana.common.web.CorrelationIdFilter;
import lk.aasana.ticketaudit.config.QueueSettings;
import lk.aasana.ticketaudit.dto.DlqRecordDto;
import lk.aasana.ticketaudit.mapper.TicketAuditMapper;
import lk.aasana.ticketaudit.repository.AuditWriter;
import lk.aasana.ticketaudit.repository.DlqRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Service
public class DlqReplayService {
    private static final Logger LOGGER = LoggerFactory.getLogger(DlqReplayService.class);
    private final JdbcTemplate jdbc;
    private final DlqRepository records;
    private final TicketAuditMapper mapper;
    private final AuditWriter audit;
    private final ObjectMapper json;
    private final SqsAsyncClient sqs;
    private final QueueSettings queues;

    public DlqReplayService(JdbcTemplate jdbc, DlqRepository records, TicketAuditMapper mapper, AuditWriter audit,
                            ObjectMapper json, SqsAsyncClient sqs, QueueSettings queues) {
        this.jdbc = jdbc;
        this.records = records;
        this.mapper = mapper;
        this.audit = audit;
        this.json = json;
        this.sqs = sqs;
        this.queues = queues;
    }

    @Transactional
    public DlqRecordDto requestReplay(UUID id, String administrator, String correlationId) {
        int scheduled = jdbc.update("""
                UPDATE dlq_records SET status = 'REPLAY_PENDING', next_attempt_at = now()
                WHERE id = ? AND status = 'PENDING'
                """, id);
        if (scheduled == 1) {
            audit.append(UUID.randomUUID(), "DlqReplayRequested", id, correlationId,
                    json.createObjectNode().put("administratorId", administrator));
        }
        return records.findById(id).map(mapper::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("Dead-letter record was not found."));
    }

    @Transactional
    public boolean publishNext() {
        var pending = jdbc.query("""
                SELECT id, payload ->> 'body' AS body, correlation_id, replay_attempts
                FROM dlq_records WHERE status = 'REPLAY_PENDING' AND next_attempt_at <= now()
                ORDER BY next_attempt_at, created_at LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (row, position) -> new Replay(row.getObject("id", UUID.class), row.getString("body"),
                row.getString("correlation_id"), row.getInt("replay_attempts")));
        if (pending.isEmpty()) {
            return false;
        }
        Replay replay = pending.getFirst();
        try (var ignored = MDC.putCloseable(CorrelationIdFilter.MDC_KEY, replay.correlationId())) {
            try {
                send(replay);
            } catch (RuntimeException failure) {
                int backoffSeconds = Math.min(300, 1 << Math.min(9, replay.attempts() + 1));
                jdbc.update("""
                        UPDATE dlq_records SET replay_attempts = replay_attempts + 1,
                            next_attempt_at = now() + (? * interval '1 second') WHERE id = ?
                        """, backoffSeconds, replay.id());
                LOGGER.warn("Could not replay dead-letter record {}, retrying in {}s ({})",
                        replay.id(), backoffSeconds, failure.getClass().getSimpleName());
                return true;
            }
            jdbc.update("""
                    UPDATE dlq_records SET status = 'REPLAYED', replayed_at = now(), next_attempt_at = NULL,
                        replay_attempts = replay_attempts + 1 WHERE id = ?
                    """, replay.id());
            return true;
        }
    }

    private void send(Replay replay) {
        var response = sqs.sendMessage(SendMessageRequest.builder().queueUrl(queues.bookingQueueUrl())
                .messageBody(replay.body())
                .messageAttributes(Map.of(CorrelationIdFilter.HEADER_NAME, MessageAttributeValue.builder()
                        .dataType("String").stringValue(replay.correlationId()).build()))
                .overrideConfiguration(options -> options.apiCallTimeout(Duration.ofSeconds(5))
                        .apiCallAttemptTimeout(Duration.ofSeconds(2))).build()).join();
        if (!StringUtils.hasText(response.messageId())) {
            throw new IllegalStateException("SQS did not confirm receipt of the replay.");
        }
    }

    private record Replay(UUID id, String body, String correlationId, int attempts) {
    }
}
