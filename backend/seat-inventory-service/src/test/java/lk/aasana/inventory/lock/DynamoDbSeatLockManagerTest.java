package lk.aasana.inventory.lock;

import lk.aasana.common.exception.DomainExceptions.SeatAlreadyTakenException;
import lk.aasana.inventory.dto.SeatHoldRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ReturnValuesOnConditionCheckFailure;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DynamoDbSeatLockManagerTest {
    private static final Instant NOW = Instant.parse("2030-02-01T12:00:00Z");
    private final SeatHoldRequest request = new SeatHoldRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    @Mock
    private DynamoDbClient dynamo;

    @Test
    void recoversAnSdkRetryThatFindsItsOwnLeaseAfterLosingTheFirstResponse() {
        when(dynamo.putItem(any(PutItemRequest.class))).thenAnswer(call -> {
            PutItemRequest sent = call.getArgument(0);
            throw ConditionalCheckFailedException.builder().item(sent.item()).build();
        });

        var lease = manager().acquire(request, "owner");
        var sent = ArgumentCaptor.forClass(PutItemRequest.class);
        verify(dynamo).putItem(sent.capture());
        assertThat(lease.expiresAt()).isEqualTo(NOW.plusSeconds(600));
        assertThat(sent.getValue().item().get("ttl").n()).isEqualTo(Long.toString(lease.expiresAt().getEpochSecond()));
        assertThat(sent.getValue().item().get("leaseToken").s()).isEqualTo(lease.token().toString());
        assertThat(sent.getValue().returnValuesOnConditionCheckFailure()).isEqualTo(ReturnValuesOnConditionCheckFailure.ALL_OLD);
    }

    @Test
    void rejectsAnotherLeaseEvenForTheSameAttendee() {
        when(dynamo.putItem(any(PutItemRequest.class))).thenThrow(ConditionalCheckFailedException.builder()
                .item(Map.of("lockOwner", AttributeValue.fromS("owner"), "leaseToken", AttributeValue.fromS("previous")))
                .build());

        assertThatThrownBy(() -> manager().acquire(request, "owner")).isInstanceOf(SeatAlreadyTakenException.class);
    }

    @Test
    void onlyDeletesTheLeaseWithTheOriginalOwnerAndToken() {
        UUID token = UUID.randomUUID();
        when(dynamo.deleteItem(any(DeleteItemRequest.class))).thenThrow(ConditionalCheckFailedException.builder().build());
        manager().release(request, "owner", token);

        var sent = ArgumentCaptor.forClass(DeleteItemRequest.class);
        verify(dynamo).deleteItem(sent.capture());
        assertThat(sent.getValue().conditionExpression()).isEqualTo("lockOwner = :userId AND leaseToken = :leaseToken");
        assertThat(sent.getValue().expressionAttributeValues()).containsEntry(":leaseToken", AttributeValue.fromS(token.toString()))
                .containsEntry(":userId", AttributeValue.fromS("owner"));
    }

    private DynamoDbSeatLockManager manager() {
        return new DynamoDbSeatLockManager(dynamo, Clock.fixed(NOW, ZoneOffset.UTC), "seat_locks");
    }
}
