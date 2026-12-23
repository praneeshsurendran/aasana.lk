package lk.aasana.booking.messaging;

import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResponse;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResultEntry;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingEventPublisherTest {
    private final UUID messageId = UUID.randomUUID();
    private final String detail = "{\"messageId\":\"" + messageId + "\",\"correlationId\":\"test-trace\"}";
    private final BookingEventPublisher.Message message = new BookingEventPublisher.Message(
            messageId, "BookingConfirmedEvent", "test-trace", detail, Instant.parse("2030-02-01T12:00:00Z"), 0);
    @Mock private EventBridgeClient events;
    @Mock private SqsClient sqs;

    @Test
    void putsTheOriginalMessageIdAndCorrelationInEventBridgeDetail() {
        when(events.putEvents(any(PutEventsRequest.class))).thenReturn(PutEventsResponse.builder().failedEntryCount(0)
                .entries(PutEventsResultEntry.builder().eventId("aws-transport-id").build()).build());

        publisher().publish(message);
        var sent = ArgumentCaptor.forClass(PutEventsRequest.class);
        verify(events).putEvents(sent.capture());
        var entry = sent.getValue().entries().getFirst();
        assertThat(entry.source()).isEqualTo("lk.aasana.booking");
        assertThat(entry.detailType()).isEqualTo("BookingConfirmedEvent");
        assertThat(entry.detail()).isEqualTo(detail);
        verifyNoInteractions(sqs);
    }

    @Test
    void rejectsAnUnsuccessfulEntryEvenWhenTheEventBridgeRequestReturnsNormally() {
        when(events.putEvents(any(PutEventsRequest.class))).thenReturn(PutEventsResponse.builder().failedEntryCount(1)
                .entries(PutEventsResultEntry.builder().errorCode("InternalFailure").build()).build());

        assertThatThrownBy(() -> publisher().publish(message)).isInstanceOf(IllegalStateException.class);
    }

    private BookingEventPublisher publisher() {
        return new BookingEventPublisher(events, sqs, JsonMapper.builder().build(), "eventbridge", "aasana", "");
    }
}
