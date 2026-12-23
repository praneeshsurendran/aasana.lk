package lk.aasana.inventory.lock;

import lk.aasana.common.exception.DomainExceptions.SeatAlreadyTakenException;
import lk.aasana.inventory.dto.SeatHoldRequest;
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
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ReturnValuesOnConditionCheckFailure;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

@Component
public class DynamoDbSeatLockManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(DynamoDbSeatLockManager.class);
    private static final Duration HOLD_WINDOW = Duration.ofMinutes(10);
    private final DynamoDbClient dynamo;
    private final Clock clock;
    private final String table;

    public DynamoDbSeatLockManager(DynamoDbClient dynamo, Clock clock,
                                   @Value("${aasana.inventory.locks-table}") String table) {
        this.dynamo = dynamo;
        this.clock = clock;
        this.table = table;
    }

    public Lease acquire(SeatHoldRequest request, String userId) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        Lease lease = new Lease(UUID.randomUUID(), now, now.plus(HOLD_WINDOW));
        AttributeValue expiry = epochSeconds(lease.expiresAt());
        AttributeValue token = string(lease.token().toString());
        try {
            dynamo.putItem(PutItemRequest.builder().tableName(table)
                    .item(Map.of(
                            "seatKey", string(key(request)),
                            "lockOwner", string(userId),
                            "holdId", string(request.holdId().toString()),
                            "leaseToken", token,
                            "expiresAt", expiry,
                            "ttl", expiry))
                    .conditionExpression("attribute_not_exists(seatKey) OR expiresAt < :now")
                    .expressionAttributeValues(Map.of(":now", epochSeconds(now)))
                    .returnValuesOnConditionCheckFailure(ReturnValuesOnConditionCheckFailure.ALL_OLD).build());
        } catch (ConditionalCheckFailedException exception) {
            // The SDK can retry the same PutItem after a successful reply was lost.
            if (!token.equals(exception.item().get("leaseToken"))) {
                throw new SeatAlreadyTakenException();
            }
        } catch (SdkException exception) {
            LOGGER.warn("Could not acquire a lock for event {} seat {} ({})",
                    request.eventId(), request.seatId(), exception.getClass().getSimpleName());
            throw new ErrorResponseException(HttpStatus.SERVICE_UNAVAILABLE, ProblemDetail.forStatusAndDetail(
                    HttpStatus.SERVICE_UNAVAILABLE, "Seat holds are temporarily unavailable."), exception);
        }
        return lease;
    }

    public void release(SeatHoldRequest request, String userId, UUID leaseToken) {
        try {
            dynamo.deleteItem(DeleteItemRequest.builder().tableName(table).key(Map.of("seatKey", string(key(request))))
                    .conditionExpression("lockOwner = :userId AND leaseToken = :leaseToken")
                    .expressionAttributeValues(Map.of(
                            ":userId", string(userId), ":leaseToken", string(leaseToken.toString()))).build());
        } catch (ConditionalCheckFailedException exception) {
            // A retry, expiry, or a newer lease can already have changed this item.
        } catch (SdkException exception) {
            LOGGER.warn("Could not remove the lock for event {} seat {} ({})",
                    request.eventId(), request.seatId(), exception.getClass().getSimpleName());
        }
    }

    private static String key(SeatHoldRequest request) {
        return request.eventId() + "#" + request.seatId();
    }

    private static AttributeValue string(String value) {
        return AttributeValue.fromS(value);
    }

    private static AttributeValue epochSeconds(Instant time) {
        return AttributeValue.fromN(Long.toString(time.getEpochSecond()));
    }

    public record Lease(UUID token, Instant acquiredAt, Instant expiresAt) {
    }
}
