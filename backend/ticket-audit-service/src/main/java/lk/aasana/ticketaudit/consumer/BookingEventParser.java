package lk.aasana.ticketaudit.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.common.events.BookingConfirmedEvent;
import lk.aasana.common.events.BookingFailedEvent;
import lk.aasana.common.web.CorrelationIdFilter;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.model.Message;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Component
public class BookingEventParser {
    private static final Pattern CORRELATION_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,127}");
    private static final Set<String> BOOKING_SOURCES = Set.of("lk.aasana.booking", "savedspot.booking");
    private final ObjectMapper json;

    public BookingEventParser(ObjectMapper json) {
        this.json = json;
    }

    public BookingMessage parse(Message message) {
        JsonNode envelope;
        try {
            envelope = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(message.body());
        } catch (JsonProcessingException exception) {
            throw new InvalidBookingEventException("The message body is not a valid JSON event envelope.", exception);
        }
        if (envelope == null || !envelope.isObject() || !BOOKING_SOURCES.contains(envelope.path("source").asText())
                || !envelope.path("detail").isObject()) {
            throw new InvalidBookingEventException("The event must contain a recognized booking source and a JSON detail object.");
        }

        JsonNode detail = envelope.get("detail");
        String type = envelope.path("detail-type").asText();
        String correlationId = correlationId(message, detail.path("correlationId").asText(null));
        try {
            return switch (type) {
                case "BookingConfirmedEvent" -> confirmed(type, detail, correlationId);
                case "BookingFailedEvent" -> {
                    BookingFailedEvent event = json.treeToValue(detail, BookingFailedEvent.class);
                    requireMetadata(event.messageId(), event.bookingId(), event.eventId(), event.attendeeId());
                    if (!bounded(event.failureCode(), 40) || event.occurredAt() == null) {
                        throw new InvalidBookingEventException("The failed booking event is missing its failure code or timestamp.");
                    }
                    yield new BookingMessage(event.messageId(), event.bookingId(), type, correlationId, detail, null);
                }
                default -> throw new InvalidBookingEventException("The booking event has an unsupported detail type.");
            };
        } catch (JsonProcessingException exception) {
            throw new InvalidBookingEventException("The booking event detail does not match its schema.", exception);
        }
    }

    private BookingMessage confirmed(String type, JsonNode detail, String correlationId) throws JsonProcessingException {
        BookingConfirmedEvent event = json.treeToValue(detail, BookingConfirmedEvent.class);
        requireMetadata(event.messageId(), event.bookingId(), event.eventId(), event.attendeeId());
        if (event.seats().isEmpty() || event.seats().size() > 10 || event.totalAmount() == null || event.occurredAt() == null) {
            throw new InvalidBookingEventException("The confirmation must include seats, a total and a timestamp.");
        }
        var seatIds = new HashSet<UUID>();
        BigDecimal total = BigDecimal.ZERO;
        for (BookingConfirmedEvent.Seat seat : event.seats()) {
            if (seat.seatId() == null || !seatIds.add(seat.seatId()) || !bounded(seat.seatLabel(), 100)
                    || seat.unitPrice() == null || seat.unitPrice().signum() < 0) {
                throw new InvalidBookingEventException("The confirmation contains an invalid or repeated seat.");
            }
            total = total.add(seat.unitPrice());
        }
        if (total.compareTo(event.totalAmount()) != 0) {
            throw new InvalidBookingEventException("The booking total does not match its seat prices.");
        }
        return new BookingMessage(event.messageId(), event.bookingId(), type, correlationId, detail, event);
    }

    public static String correlationId(Message message, String detailId) {
        if (detailId != null && CORRELATION_ID.matcher(detailId).matches()) {
            return detailId;
        }
        var attr = message.messageAttributes().get(CorrelationIdFilter.HEADER_NAME);
        String value = attr == null ? null : attr.stringValue();
        return value != null && CORRELATION_ID.matcher(value).matches() ? value : UUID.randomUUID().toString();
    }

    private static void requireMetadata(UUID messageId, UUID bookingId, UUID eventId, String attendeeId) {
        if (messageId == null || bookingId == null || eventId == null || !bounded(attendeeId, 255)) {
            throw new InvalidBookingEventException("The booking event is missing its identifiers.");
        }
    }

    private static boolean bounded(String value, int maxLength) {
        return value != null && !value.isBlank() && value.length() <= maxLength && value.indexOf(0) == -1;
    }

    public record BookingMessage(UUID messageId, UUID bookingId, String type, String correlationId,
                                 JsonNode detail, BookingConfirmedEvent confirmation) {
    }
}
