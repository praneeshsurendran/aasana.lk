package lk.aasana.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.booking.client.InventoryRejectedException;
import lk.aasana.booking.client.InventoryUnavailableException;
import lk.aasana.booking.client.SeatInventoryClient;
import lk.aasana.booking.client.SeatInventoryClient.Batch;
import lk.aasana.booking.client.SeatInventoryClient.BatchStatus;
import lk.aasana.booking.client.SeatInventoryClient.Caller;
import lk.aasana.booking.client.SeatInventoryClient.HoldState;
import lk.aasana.booking.client.SeatInventoryClient.Receipt;
import lk.aasana.booking.client.SeatInventoryClient.SeatRequest;
import lk.aasana.booking.dto.BookingRequest;
import lk.aasana.booking.dto.BookingResponse;
import lk.aasana.booking.messaging.BookingOutbox;
import lk.aasana.booking.service.BookingService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;
import software.amazon.awssdk.services.sqs.model.SqsException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "JWT_ISSUER=https://issuer.example.test",
        "aasana.booking.jobs-enabled=false", "aasana.booking.transport=sqs",
        "aasana.booking.queue-url=https://sqs.us-east-1.amazonaws.com/000000000000/booking-events-queue"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@EnabledIf("postgresAvailable")
class BookingPostgresIT {
    private static final String TEST_DB_URL = System.getenv("BOOKING_TEST_DB_URL");
    private static final String ATTENDEE = "booking-attendee";
    private static PostgreSQLContainer<?> postgres;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private BookingOutbox outbox;
    @Autowired
    private BookingService bookings;
    @MockitoBean
    private DynamoDbClient dynamo;
    @MockitoBean
    private SeatInventoryClient inventory;
    @MockitoBean
    private SqsClient sqs;
    @MockitoBean
    private EventBridgeClient eventBridge;

    private final Map<String, Map<String, AttributeValue>> keys = new ConcurrentHashMap<>();

    static boolean postgresAvailable() {
        boolean available = TEST_DB_URL != null || DockerClientFactory.instance().isDockerAvailable();
        if (!available && Boolean.getBoolean("aasana.requirePostgresIT")) {
            throw new IllegalStateException("PostgreSQL integration tests require a test database or Docker.");
        }
        return available;
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        if (TEST_DB_URL != null) {
            registry.add("spring.datasource.url", () -> TEST_DB_URL);
            registry.add("spring.datasource.username", () -> System.getenv("BOOKING_TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("BOOKING_TEST_DB_PASSWORD", ""));
        } else {
            postgres = new PostgreSQLContainer<>("postgres:15-alpine");
            postgres.start();
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        }
    }

    @AfterAll
    static void stopContainer() {
        if (postgres != null) {
            postgres.stop();
        }
    }

    @BeforeEach
    void configureDynamo() {
        when(dynamo.getItem(any(GetItemRequest.class))).thenAnswer(invocation -> {
            GetItemRequest request = invocation.getArgument(0);
            return GetItemResponse.builder().item(keys.getOrDefault(request.key().get("idempotencyKey").s(), Map.of())).build();
        });
        when(dynamo.putItem(any(PutItemRequest.class))).thenAnswer(invocation -> {
            PutItemRequest request = invocation.getArgument(0);
            assertThat(request.conditionExpression()).contains("attribute_not_exists(idempotencyKey)");
            var previous = keys.putIfAbsent(request.item().get("idempotencyKey").s(), request.item());
            if (previous != null) {
                throw ConditionalCheckFailedException.builder().item(previous).build();
            }
            return PutItemResponse.builder().build();
        });
        when(dynamo.updateItem(any(UpdateItemRequest.class))).thenAnswer(invocation -> {
            UpdateItemRequest request = invocation.getArgument(0);
            keys.computeIfPresent(request.key().get("idempotencyKey").s(), (key, item) -> {
                var updated = new HashMap<>(item);
                updated.put("responsePayload", request.expressionAttributeValues().get(":payload"));
                updated.put("statusCode", request.expressionAttributeValues().get(":status"));
                return updated;
            });
            return UpdateItemResponse.builder().build();
        });
    }

    @Test
    void checkoutReplaysTheCachedResultAndEnforcesOwnership() throws Exception {
        BookingRequest request = request();
        UUID key = UUID.randomUUID();
        mockHolds();
        when(inventory.confirm(any(), any())).thenAnswer(invocation -> confirmed(invocation.getArgument(0)));

        BookingResponse first = response(checkout(key, request, ATTENDEE).andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(48.5)));
        BookingRequest reversed = new BookingRequest(request.eventId(), request.seatIds().reversed());
        assertThat(response(checkout(key, reversed, ATTENDEE).andExpect(status().isCreated()))).isEqualTo(first);
        checkout(key, request(), ATTENDEE).andExpect(status().isConflict());
        checkout(key, request, "another-attendee").andExpect(status().isConflict());
        verify(inventory, times(2)).hold(any(), any());
        verify(inventory).confirm(any(), eq(new Caller(ATTENDEE, "checkout-correlation")));
        assertThat(keys.get(key.toString()).get("statusCode").n()).isEqualTo("201");

        mvc.perform(asUser(get("/api/bookings/{id}", first.id()), "another-attendee", "ATTENDEE"))
                .andExpect(status().isNotFound());
        mvc.perform(asUser(get("/api/bookings/{id}", first.id()), "acceptance-admin", "ADMIN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(first.id().toString()));
        mvc.perform(asUser(get("/api/bookings/me").param("size", "1"), ATTENDEE, "ATTENDEE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].attendeeId").value(ATTENDEE))
                .andExpect(jsonPath("$.totalElements").isNumber());
        assertThat(outboxCount(first.id())).isOne();
    }

    @Test
    void aConcurrentDuplicateReturnsPendingWithoutHoldingSeatsAgain() throws Exception {
        BookingRequest request = request();
        UUID key = UUID.randomUUID();
        mockHolds();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch proceed = new CountDownLatch(1);
        when(inventory.confirm(any(), any())).thenAnswer(invocation -> {
            entered.countDown();
            assertThat(proceed.await(10, TimeUnit.SECONDS)).isTrue();
            return confirmed(invocation.getArgument(0));
        });
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = workers.submit(() -> response(checkout(key, request, "concurrent").andExpect(status().isCreated())));
            try {
                assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
                BookingResponse pending = response(checkout(key, request, "concurrent")
                        .andExpect(status().isAccepted()).andExpect(header().string("Retry-After", "2")));
                proceed.countDown();
                assertThat(first.get(10, TimeUnit.SECONDS).id()).isEqualTo(pending.id());
            } finally {
                proceed.countDown();
            }
        }
        verify(inventory, times(2)).hold(any(), any());
        verify(inventory).confirm(any(), any());
    }

    @Test
    void lostConfirmationReplyIsReconciledWithoutConfirmingAgainAndOutboxRetriesWithSameMessageId() throws Exception {
        UUID key = UUID.randomUUID();
        BookingRequest request = request();
        mockHolds();
        when(inventory.confirm(any(), any())).thenThrow(new InventoryUnavailableException("lost reply"));
        when(inventory.supportsRecovery()).thenReturn(true);
        when(inventory.inspect(any(), eq("recovering"), eq("checkout-correlation"))).thenReturn(BatchStatus.CONFIRMED);
        BookingResponse pending = response(checkout(key, request, "recovering").andExpect(status().isAccepted()));
        assertThat(outboxCount(pending.id())).isZero();

        jdbc.update("UPDATE bookings SET reconcile_after = now() WHERE id = ?", pending.id());
        bookings.reconcilePending();
        checkout(key, request, "recovering").andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        verify(inventory).confirm(any(), any());
        assertThat(outboxCount(pending.id())).isOne();

        jdbc.update("UPDATE booking_outbox SET next_attempt_at = '2000-01-01' WHERE booking_id = ?", pending.id());
        when(sqs.sendMessage(any(SendMessageRequest.class))).thenThrow(SqsException.builder().message("busy").build())
                .thenReturn(SendMessageResponse.builder().messageId("queue-message").build());
        assertThat(outbox.publishNext()).isTrue();
        assertThat(jdbc.queryForObject("SELECT published_at IS NULL FROM booking_outbox WHERE booking_id = ?", Boolean.class,
                pending.id())).isTrue();
        jdbc.update("UPDATE booking_outbox SET next_attempt_at = '2000-01-01' WHERE booking_id = ?", pending.id());
        assertThat(outbox.publishNext()).isTrue();
        ArgumentCaptor<SendMessageRequest> sent = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqs, times(2)).sendMessage(sent.capture());
        assertThat(sent.getAllValues().getFirst().messageBody()).isEqualTo(sent.getValue().messageBody());
        assertThat(sent.getValue().messageAttributes().get("X-Correlation-Id").stringValue()).isEqualTo("checkout-correlation");
        var detail = json.readTree(sent.getValue().messageBody()).get("detail");
        assertThat(detail.get("bookingId").asText()).isEqualTo(pending.id().toString());
        assertThat(detail.get("seats").size()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT published_at IS NOT NULL FROM booking_outbox WHERE booking_id = ?", Boolean.class,
                pending.id())).isTrue();
    }

    @Test
    void seatConflictPersistsFailureAndReleasesHolds() throws Exception {
        BookingRequest request = request();
        UUID key = UUID.randomUUID();
        when(inventory.hold(any(), any())).thenAnswer(invocation -> receipt(invocation.getArgument(0), HoldState.ACTIVE))
                .thenThrow(new InventoryRejectedException(409));
        BookingResponse failed = response(checkout(key, request, "conflicted").andExpect(status().isConflict())
                .andExpect(jsonPath("$.failureCode").value("SEAT_UNAVAILABLE")));
        checkout(key, request, "conflicted").andExpect(status().isConflict());
        verify(inventory, never()).confirm(any(), any());
        verify(inventory, times(2)).release(any(), any());
        assertThat(jdbc.queryForObject("SELECT event_type FROM booking_outbox WHERE booking_id = ?", String.class,
                failed.id())).isEqualTo("BookingFailedEvent");
    }

    @Test
    void heldSeatsAreBoundToOneBookingEvenWhenInventoryReturnsTheSameActiveReceipts() throws Exception {
        BookingRequest selection = request();
        var holds = selection.seatIds().stream()
                .map(seat -> new BookingRequest.HeldSeat(seat, UUID.randomUUID())).toList();
        BookingRequest input = new BookingRequest(selection.eventId(), selection.seatIds(), holds);
        when(inventory.activeHolds(any(), any())).thenAnswer(invocation -> {
            Batch batch = invocation.getArgument(0);
            return batch.holds().stream()
                    .map(hold -> receipt(new SeatRequest(batch.eventId(), hold.seatId(), hold.holdId()), HoldState.ACTIVE))
                    .toList();
        });
        when(inventory.confirm(any(), any())).thenAnswer(invocation -> confirmed(invocation.getArgument(0)));

        UUID key = UUID.randomUUID();
        BookingResponse first = response(checkout(key, input, ATTENDEE).andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(48.5)));
        BookingRequest reordered = new BookingRequest(input.eventId(), input.seatIds().reversed(), holds.reversed());
        assertThat(response(checkout(key, reordered, ATTENDEE).andExpect(status().isCreated()))).isEqualTo(first);
        checkout(key, selection, ATTENDEE).andExpect(status().isConflict());

        UUID duplicateKey = UUID.randomUUID();
        checkout(duplicateKey, input, ATTENDEE).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM bookings WHERE idempotency_key = ?", Integer.class,
                duplicateKey)).isZero();
        verify(inventory, never()).hold(any(), any());
        verify(inventory).confirm(any(), any());
    }

    private void mockHolds() {
        when(inventory.hold(any(), any())).thenAnswer(invocation -> receipt(invocation.getArgument(0), HoldState.ACTIVE));
    }

    private static List<Receipt> confirmed(Batch booking) {
        return booking.holds().stream().map(hold -> receipt(new SeatRequest(booking.eventId(), hold.seatId(), hold.holdId()),
                HoldState.CONFIRMED)).toList();
    }

    private static Receipt receipt(SeatRequest request, HoldState status) {
        return new Receipt(request.holdId(), request.eventId(), request.seatId(), "A-1-7",
                new BigDecimal("24.25"), Instant.now().plusSeconds(600), status);
    }

    private static BookingRequest request() {
        return new BookingRequest(UUID.randomUUID(), List.of(UUID.randomUUID(), UUID.randomUUID()));
    }

    private ResultActions checkout(UUID key, BookingRequest request, String attendeeId) throws Exception {
        return mvc.perform(asUser(post("/api/bookings"), attendeeId, "ATTENDEE")
                .header("Idempotency-Key", key).header("X-Correlation-Id", "checkout-correlation")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request)));
    }

    private BookingResponse response(ResultActions exchange) throws Exception {
        return json.readValue(exchange.andReturn().getResponse().getContentAsByteArray(), BookingResponse.class);
    }

    private int outboxCount(UUID bookingId) {
        return jdbc.queryForObject("SELECT count(*) FROM booking_outbox WHERE booking_id = ?", Integer.class, bookingId);
    }

    private static MockHttpServletRequestBuilder asUser(MockHttpServletRequestBuilder call, String user, String role) {
        return call.header("X-Dev-User", user).header("X-Dev-Roles", role);
    }
}
