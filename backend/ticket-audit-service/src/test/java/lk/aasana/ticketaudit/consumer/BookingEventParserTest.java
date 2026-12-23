package lk.aasana.ticketaudit.consumer;

import com.fasterxml.jackson.databind.json.JsonMapper;
import lk.aasana.common.events.BookingConfirmedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BookingEventParserTest {
    private final JsonMapper json = JsonMapper.builder().findAndAddModules().build();
    private final BookingEventParser parser = new BookingEventParser(json);
    private final BookingConfirmedEvent.Seat seat = new BookingConfirmedEvent.Seat(
            UUID.randomUUID(), "A-A-1", new BigDecimal("20.00"));

    @ParameterizedTest
    @ValueSource(strings = {"lk.aasana.booking", "savedspot.booking"})
    void usesThePersistedBookingEventIdForCurrentAndQueuedEvents(String source) throws Exception {
        var event = confirmation(List.of(seat), seat.unitPrice());
        var parsed = parser.parse(message(envelope(event, source)));

        assertThat(parsed.messageId()).isEqualTo(event.messageId());
        assertThat(parsed.bookingId()).isEqualTo(event.bookingId());
        assertThat(parsed.correlationId()).isEqualTo(event.correlationId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "null", "{}", "{\"source\":\"other\",\"detail\":{}}"})
    void rejectsMalformedOrUnrelatedMessages(String body) {
        assertThatThrownBy(() -> parser.parse(message(body))).isInstanceOf(InvalidBookingEventException.class);
    }

    @Test
    void rejectsDuplicateSeatsAndMismatchedTotalsBeforeIssuance() throws Exception {
        String repeated = envelope(confirmation(List.of(seat, seat), seat.unitPrice().multiply(BigDecimal.valueOf(2))));
        String wrongTotal = envelope(confirmation(List.of(seat), BigDecimal.ZERO));

        assertThatThrownBy(() -> parser.parse(message(repeated))).isInstanceOf(InvalidBookingEventException.class);
        assertThatThrownBy(() -> parser.parse(message(wrongTotal))).isInstanceOf(InvalidBookingEventException.class);
    }

    @Test
    void rejectsTrailingContentAfterAValidEnvelope() throws Exception {
        String body = envelope(confirmation(List.of(seat), seat.unitPrice())) + " {}";
        assertThatThrownBy(() -> parser.parse(message(body))).isInstanceOf(InvalidBookingEventException.class);
    }

    private BookingConfirmedEvent confirmation(List<BookingConfirmedEvent.Seat> seats, BigDecimal total) {
        return new BookingConfirmedEvent(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "attendee",
                seats, total, "booking-trace", Instant.parse("2030-02-01T12:00:00Z"));
    }

    private String envelope(BookingConfirmedEvent event) throws Exception {
        return envelope(event, "lk.aasana.booking");
    }

    private String envelope(BookingConfirmedEvent event, String source) throws Exception {
        return json.writeValueAsString(Map.of("id", UUID.randomUUID(), "source", source,
                "detail-type", "BookingConfirmedEvent", "detail", event));
    }

    private static Message message(String body) {
        return Message.builder().messageId(UUID.randomUUID().toString()).body(body)
                .messageAttributes(Map.of("X-Correlation-Id", MessageAttributeValue.builder()
                        .dataType("String").stringValue("transport-trace").build())).build();
    }
}
