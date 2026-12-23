package lk.aasana.booking.idempotency;

import com.fasterxml.jackson.databind.json.JsonMapper;
import lk.aasana.booking.dto.BookingResponse;
import lk.aasana.booking.entity.BookingStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyStoreTest {
    private static final Instant NOW = Instant.parse("2030-02-01T12:00:00Z");
    private final JsonMapper json = JsonMapper.builder().findAndAddModules().build();
    private final IdempotencyStore.Key key = new IdempotencyStore.Key(UUID.randomUUID(), "attendee", "seat-selection");
    private final BookingResponse booking = new BookingResponse(UUID.randomUUID(), key.attendeeId(), UUID.randomUUID(),
            BookingStatus.CONFIRMED, new BigDecimal("18.00"), NOW, null, List.of());
    @Mock
    private DynamoDbClient dynamo;

    @Test
    void storesAStableBookingIdWithA24HourReservation() {
        UUID id = store().reserve(key);
        var sent = ArgumentCaptor.forClass(PutItemRequest.class);
        verify(dynamo).putItem(sent.capture());
        assertThat(sent.getValue().conditionExpression()).contains("attribute_not_exists(idempotencyKey)");
        assertThat(sent.getValue().item().get("ttl").n()).isEqualTo(Long.toString(NOW.plusSeconds(86_400).getEpochSecond()));
        assertThat(sent.getValue().item().get("bookingId").s()).isEqualTo(id.toString());
    }

    @Test
    void servesTheCachedResultOnlyForTheOriginalAttendeeAndSeatSelection() throws Exception {
        when(dynamo.getItem(any(GetItemRequest.class))).thenReturn(GetItemResponse.builder().item(cached()).build());

        assertThat(store().findCached(key)).contains(booking);
        assertThat(store().findCached(new IdempotencyStore.Key(key.id(), "another-user", key.signature()))).isEmpty();
        assertThat(store().findCached(new IdempotencyStore.Key(key.id(), key.attendeeId(), "different-seats"))).isEmpty();
    }

    @Test
    void treatsMissingOrExpiredCacheTtlAsACacheMiss() throws Exception {
        var missing = cached();
        missing.remove("ttl");
        var expired = cached();
        expired.put("ttl", AttributeValue.fromN(Long.toString(NOW.getEpochSecond())));
        when(dynamo.getItem(any(GetItemRequest.class))).thenReturn(GetItemResponse.builder().item(missing).build(),
                GetItemResponse.builder().item(expired).build());

        assertThat(store().findCached(key)).isEmpty();
        assertThat(store().findCached(key)).isEmpty();
    }

    private Map<String, AttributeValue> cached() throws Exception {
        return new HashMap<>(Map.of("attendeeId", AttributeValue.fromS(key.attendeeId()),
                "requestSignature", AttributeValue.fromS(key.signature()),
                "responsePayload", AttributeValue.fromS(json.writeValueAsString(booking)),
                "ttl", AttributeValue.fromN(Long.toString(NOW.plusSeconds(60).getEpochSecond()))));
    }

    private IdempotencyStore store() {
        return new IdempotencyStore(dynamo, json, Clock.fixed(NOW, ZoneOffset.UTC), "idempotency_keys");
    }
}
