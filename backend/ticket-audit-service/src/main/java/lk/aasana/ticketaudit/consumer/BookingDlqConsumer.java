package lk.aasana.ticketaudit.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.common.web.CorrelationIdFilter;
import lk.aasana.ticketaudit.config.QueueSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;

import java.util.UUID;

@Component
public class BookingDlqConsumer {
    private static final Logger LOGGER = LoggerFactory.getLogger(BookingDlqConsumer.class);
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final BookingEventParser parser;
    private final QueueSettings queues;

    public BookingDlqConsumer(JdbcTemplate jdbc, ObjectMapper json, BookingEventParser parser, QueueSettings queues) {
        this.jdbc = jdbc;
        this.json = json;
        this.parser = parser;
        this.queues = queues;
    }

    @Transactional
    public void consume(Message message) {
        String source = message.attributes().getOrDefault(
                MessageSystemAttributeName.DEAD_LETTER_QUEUE_SOURCE_ARN, queues.bookingQueueUrl());
        String correlationId;
        String reason;
        try {
            correlationId = parser.parse(message).correlationId();
            reason = deliveryError(message);
        } catch (InvalidBookingEventException exception) {
            correlationId = BookingEventParser.correlationId(message, null);
            reason = exception.getMessage();
        }
        // Wrapping the raw text also preserves invalid JSON for inspection and exact replay.
        String payload = json.createObjectNode().put("body", message.body()).toString();
        try (var ignored = MDC.putCloseable(CorrelationIdFilter.MDC_KEY, correlationId)) {
            int inserted = jdbc.update("""
                    INSERT INTO dlq_records (id, sqs_message_id, original_topic, payload, error_reason, correlation_id, status)
                    VALUES (?, ?, ?, CAST(? AS jsonb), ?, ?, 'PENDING')
                    ON CONFLICT (sqs_message_id) DO NOTHING
                    """, UUID.randomUUID(), message.messageId(), source, payload, reason, correlationId);
            if (inserted == 1) {
                LOGGER.warn("Stored dead-letter booking message {}", message.messageId());
            }
        }
    }

    private static String deliveryError(Message message) {
        var attribute = message.messageAttributes().get("ERROR_CODE");
        if (attribute != null && attribute.stringValue() != null) {
            return "Delivery failure: " + attribute.stringValue();
        }
        return "SQS redrive after repeated delivery. The source processing exception was unavailable.";
    }
}
