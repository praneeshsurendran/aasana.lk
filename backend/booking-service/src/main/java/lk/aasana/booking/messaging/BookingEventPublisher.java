package lk.aasana.booking.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.common.web.CorrelationIdFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequestEntry;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Component
public class BookingEventPublisher {
    private static final String SOURCE = "lk.aasana.booking";
    private final EventBridgeClient events;
    private final SqsClient sqs;
    private final ObjectMapper json;
    private final String transport;
    private final String bus;
    private final String queueUrl;

    public BookingEventPublisher(EventBridgeClient events, SqsClient sqs, ObjectMapper json,
                                 @Value("${aasana.booking.transport}") String transport,
                                 @Value("${aasana.booking.bus}") String bus,
                                 @Value("${aasana.booking.queue-url}") String queueUrl) {
        Assert.isTrue("eventbridge".equals(transport) || "sqs".equals(transport),
                "BOOKING_EVENT_TRANSPORT must be eventbridge or sqs.");
        Assert.hasText("sqs".equals(transport) ? queueUrl : bus, "The selected booking event destination is required.");
        this.events = events;
        this.sqs = sqs;
        this.json = json;
        this.transport = transport;
        this.bus = bus;
        this.queueUrl = queueUrl;
    }

    public void publish(Message message) {
        if ("sqs".equals(transport)) {
            sqs.sendMessage(SendMessageRequest.builder().queueUrl(queueUrl).messageBody(envelope(message))
                    .messageAttributes(Map.of(CorrelationIdFilter.HEADER_NAME, MessageAttributeValue.builder()
                            .dataType("String").stringValue(message.correlationId()).build())).build());
            return;
        }
        var result = events.putEvents(PutEventsRequest.builder().entries(PutEventsRequestEntry.builder()
                .eventBusName(bus).source(SOURCE).detailType(message.type())
                .detail(message.payload()).time(message.occurredAt()).build()).build());
        if (!Integer.valueOf(0).equals(result.failedEntryCount()) || result.entries().size() != 1
                || !StringUtils.hasText(result.entries().getFirst().eventId())) {
            throw new IllegalStateException("EventBridge did not accept booking event " + message.id());
        }
    }

    private String envelope(Message message) {
        try {
            return json.writeValueAsString(Map.of("source", SOURCE, "detail-type", message.type(),
                    "id", message.id(), "time", message.occurredAt(), "detail", json.readTree(message.payload())));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot encode booking event " + message.id(), exception);
        }
    }

    public record Message(UUID id, String type, String correlationId, String payload, Instant occurredAt, int attempts) {
    }
}
