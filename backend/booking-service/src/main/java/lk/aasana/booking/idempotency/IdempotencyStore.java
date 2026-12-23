package lk.aasana.booking.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.booking.dto.BookingResponse;
import lk.aasana.booking.entity.BookingStatus;
import lk.aasana.common.exception.DomainExceptions.ConflictException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponseException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ReturnValuesOnConditionCheckFailure;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class IdempotencyStore {
    private static final Logger LOGGER = LoggerFactory.getLogger(IdempotencyStore.class);
    private static final Duration TTL = Duration.ofHours(24);
    private final DynamoDbClient dynamo;
    private final ObjectMapper json;
    private final Clock clock;
    private final String table;

    public IdempotencyStore(DynamoDbClient dynamo, ObjectMapper json, Clock clock,
                            @Value("${aasana.booking.idempotency-table}") String table) {
        this.dynamo = dynamo;
        this.json = json;
        this.clock = clock;
        this.table = table;
    }

    public Optional<BookingResponse> findCached(Key key) {
        try {
            var item = dynamo.getItem(GetItemRequest.builder().tableName(table)
                    .key(primaryKey(key)).consistentRead(true).build()).item();
            var expiry = item.get("ttl");
            if (sameRequest(item, key) && item.containsKey("responsePayload") && expiry != null
                    && Long.parseLong(expiry.n()) > clock.instant().getEpochSecond()) {
                BookingResponse response = json.readValue(item.get("responsePayload").s(), BookingResponse.class);
                if (response != null && (response.status() == BookingStatus.CONFIRMED || response.status() == BookingStatus.FAILED)
                        && key.attendeeId().equals(response.attendeeId())) {
                    return Optional.of(response);
                }
            }
        } catch (SdkException | JsonProcessingException | IllegalArgumentException exception) {
            LOGGER.warn("Could not read booking idempotency cache ({})", exception.getClass().getSimpleName());
        }
        return Optional.empty();
    }

    public UUID reserve(Key key) {
        UUID bookingId = UUID.randomUUID();
        var now = clock.instant();
        try {
            dynamo.putItem(PutItemRequest.builder().tableName(table)
                    .item(Map.of(
                            "idempotencyKey", text(key.id().toString()), "attendeeId", text(key.attendeeId()),
                            "requestSignature", text(key.signature()), "bookingId", text(bookingId.toString()),
                            "ttl", number(now.plus(TTL).getEpochSecond())))
                    .conditionExpression("attribute_not_exists(idempotencyKey) OR #ttl <= :now")
                    .expressionAttributeNames(Map.of("#ttl", "ttl"))
                    .expressionAttributeValues(Map.of(":now", number(now.getEpochSecond())))
                    .returnValuesOnConditionCheckFailure(ReturnValuesOnConditionCheckFailure.ALL_OLD).build());
            return bookingId;
        } catch (ConditionalCheckFailedException exception) {
            var previous = exception.item();
            if (!sameRequest(previous, key)) {
                throw new ConflictException("This idempotency key is already bound to a different checkout.");
            }
            return UUID.fromString(previous.get("bookingId").s());
        } catch (SdkException exception) {
            LOGGER.warn("Could not reserve a booking idempotency key ({})", exception.getClass().getSimpleName());
            throw new ErrorResponseException(HttpStatus.SERVICE_UNAVAILABLE, ProblemDetail.forStatusAndDetail(
                    HttpStatus.SERVICE_UNAVAILABLE, "New checkouts are temporarily unavailable."), exception);
        }
    }

    public void cacheResult(Key key, BookingResponse response) {
        try {
            dynamo.updateItem(UpdateItemRequest.builder().tableName(table).key(primaryKey(key))
                    .updateExpression("SET responsePayload = :payload, statusCode = :status")
                    .conditionExpression("attendeeId = :attendee AND requestSignature = :signature AND bookingId = :booking")
                    .expressionAttributeValues(Map.of(
                            ":attendee", text(key.attendeeId()), ":signature", text(key.signature()),
                            ":booking", text(response.id().toString()), ":payload", text(json.writeValueAsString(response)),
                            ":status", number(response.status() == BookingStatus.CONFIRMED ? 201 : 409))).build());
        } catch (ConditionalCheckFailedException ignored) {
            // The durable result remains available after DynamoDB removes the cache entry.
        } catch (SdkException | JsonProcessingException exception) {
            LOGGER.warn("Could not cache the result of booking {} ({})", response.id(), exception.getClass().getSimpleName());
        }
    }

    private static boolean sameRequest(Map<String, AttributeValue> item, Key key) {
        return text(key.attendeeId()).equals(item.get("attendeeId"))
                && text(key.signature()).equals(item.get("requestSignature"));
    }

    private static Map<String, AttributeValue> primaryKey(Key key) {
        return Map.of("idempotencyKey", text(key.id().toString()));
    }

    private static AttributeValue text(String value) {
        return AttributeValue.fromS(value);
    }

    private static AttributeValue number(long value) {
        return AttributeValue.fromN(Long.toString(value));
    }

    public record Key(UUID id, String attendeeId, String signature) {
    }
}
