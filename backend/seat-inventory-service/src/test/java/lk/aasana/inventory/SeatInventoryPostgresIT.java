package lk.aasana.inventory;

import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.common.exception.DomainExceptions.SeatAlreadyTakenException;
import lk.aasana.inventory.dto.BatchSeatRequest;
import lk.aasana.inventory.dto.HoldResponse;
import lk.aasana.inventory.dto.InitializeSeatsRequest;
import lk.aasana.inventory.dto.InitializeSeatsRequest.SeatInput;
import lk.aasana.inventory.dto.SeatDto;
import lk.aasana.inventory.dto.SeatHoldRequest;
import lk.aasana.inventory.entity.HoldStatus;
import lk.aasana.inventory.lock.DynamoDbSeatLockManager.Lease;
import lk.aasana.inventory.service.SeatHoldTransactions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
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
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"JWT_ISSUER=https://issuer.example.test", "aasana.inventory.booking-token=test-booking-token"})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@EnabledIf("postgresAvailable")
class SeatInventoryPostgresIT {
    private static final String TEST_DB_URL = System.getenv("SEAT_TEST_DB_URL");
    private static final Instant START = Instant.parse("2030-06-01T12:00:00Z");
    private static PostgreSQLContainer<?> postgres;

    private final Map<String, Map<String, AttributeValue>> dynamoItems = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> now = new AtomicReference<>(START);

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private SeatHoldTransactions transactions;
    @MockitoBean
    private DynamoDbClient dynamo;
    @MockitoBean
    private Clock clock;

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
            registry.add("spring.datasource.username", () -> System.getenv("SEAT_TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("SEAT_TEST_DB_PASSWORD", ""));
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
    void configureDynamoFake() {
        when(clock.instant()).thenAnswer(invocation -> now.get());
        when(dynamo.putItem(any(PutItemRequest.class))).thenAnswer(invocation -> {
            PutItemRequest request = invocation.getArgument(0);
            assertThat(request.conditionExpression()).isEqualTo("attribute_not_exists(seatKey) OR expiresAt < :now");
            Map<String, AttributeValue> item = request.item();
            dynamoItems.compute(item.get("seatKey").s(), (key, current) -> {
                long timestamp = Long.parseLong(request.expressionAttributeValues().get(":now").n());
                if (current != null && Long.parseLong(current.get("expiresAt").n()) >= timestamp) {
                    throw ConditionalCheckFailedException.builder().item(current).build();
                }
                return item;
            });
            return PutItemResponse.builder().build();
        });
        when(dynamo.deleteItem(any(DeleteItemRequest.class))).thenAnswer(invocation -> {
            DeleteItemRequest request = invocation.getArgument(0);
            assertThat(request.conditionExpression()).isEqualTo("lockOwner = :userId AND leaseToken = :leaseToken");
            dynamoItems.compute(request.key().get("seatKey").s(), (key, current) -> {
                Map<String, AttributeValue> values = request.expressionAttributeValues();
                if (current == null || !current.get("lockOwner").equals(values.get(":userId"))
                        || !current.get("leaseToken").equals(values.get(":leaseToken"))) {
                    throw ConditionalCheckFailedException.builder().build();
                }
                return null;
            });
            return DeleteItemResponse.builder().build();
        });
    }

    @Test
    void exactlyOneOfTwentyConcurrentHttpRequestsHoldsASeatAndCanConfirmIt() throws Exception {
        SeatHoldRequest winnerSeat = newSeat();
        List<SeatHoldRequest> requests = Collections.synchronizedList(new ArrayList<>());
        List<Integer> results = contend(index -> {
            SeatHoldRequest request = anotherHold(winnerSeat);
            int result = mvc.perform(attendee("/api/seats/hold", "attendee-" + index, request))
                    .andReturn().getResponse().getStatus();
            if (result == 200) {
                requests.add(request);
            }
            return result;
        });
        assertThat(results).containsOnly(200, 409);
        assertThat(results).filteredOn(code -> code == 409).hasSize(19);
        assertThat(requests).hasSize(1);
        int winner = results.indexOf(200);
        SeatHoldRequest held = requests.getFirst();
        String owner = "attendee-" + winner;
        assertThat(countHolds(held)).isEqualTo(1);
        assertThat(dynamoItems.get(key(held)).get("ttl").n()).isEqualTo(Long.toString(START.plusSeconds(600).getEpochSecond()));
        mvc.perform(attendee("/api/seats/hold", owner, held))
                .andExpect(status().isOk()).andExpect(jsonPath("$.holdId").value(held.holdId().toString()));
        mvc.perform(attendee("/api/seats/release", "another-attendee", held))
                .andExpect(status().isForbidden());
        mvc.perform(attendee("/api/seats/confirm", owner, held))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        mvc.perform(attendee("/api/seats/confirm", owner, held))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        mvc.perform(attendee("/api/seats/release", owner, held)).andExpect(status().isConflict());
        mvc.perform(attendee("/api/seats/hold", "another-attendee", anotherHold(held))).andExpect(status().isConflict());
        mvc.perform(get("/api/events/{id}/seats", held.eventId())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("BOOKED"));
        assertThat(dynamoItems).doesNotContainKey(key(held));
        assertThat(jdbc.queryForObject("SELECT version FROM seats WHERE id = ?", Long.class, held.seatId()))
                .isEqualTo(2L);
    }

    @Test
    void postgresStillAllowsOneHoldWhenTwentyWritersReachIt() throws Exception {
        SeatHoldRequest seat = newSeat();
        List<Integer> results = contend(index -> {
            SeatHoldRequest request = anotherHold(seat);
            try {
                HoldResponse response = transactions.place(request, "attendee-" + index,
                        new Lease(UUID.randomUUID(), START, START.plusSeconds(600)));
                assertThat(response.status()).isEqualTo(HoldStatus.ACTIVE);
                return 200;
            } catch (SeatAlreadyTakenException exception) {
                return 409;
            }
        });
        assertThat(results).containsOnly(200, 409).filteredOn(code -> code == 409).hasSize(19);
        assertThat(countHolds(seat)).isEqualTo(1);
    }

    @Test
    void expiredHoldIsReclaimedAndOldReleaseCannotRemoveTheNewLeaseForTheSameOwner() throws Exception {
        SeatHoldRequest previous = newSeat();
        mvc.perform(attendee("/api/seats/hold", "attendee-1", previous))
                .andExpect(status().isOk()).andExpect(jsonPath("$.expiresAt").value(START.plusSeconds(600).toString()));
        now.set(START.plusSeconds(601));

        mvc.perform(get("/api/events/{id}/seats", previous.eventId())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"));
        mvc.perform(attendee("/api/seats/confirm", "attendee-1", previous))
                .andExpect(status().isConflict());

        SeatHoldRequest replacement = anotherHold(previous);
        mvc.perform(attendee("/api/seats/hold", "attendee-1", replacement)).andExpect(status().isOk());
        mvc.perform(attendee("/api/seats/release", "attendee-1", previous))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("EXPIRED"));
        assertThat(dynamoItems.get(key(replacement)).get("holdId").s()).isEqualTo(replacement.holdId().toString());
        mvc.perform(get("/api/events/{id}/seats", previous.eventId())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("HELD"));
        mvc.perform(attendee("/api/seats/release", "attendee-1", replacement))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RELEASED"));
        mvc.perform(attendee("/api/seats/release", "attendee-1", replacement))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RELEASED"));
        assertThat(dynamoItems).doesNotContainKey(key(replacement));
    }

    @Test
    void duplicateInitializationRollsBackTheEntireBatch() throws Exception {
        SeatHoldRequest seat = newSeat();
        initialize(seat.eventId(), List.of(input(1), input(2))).andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get("/api/events/{id}/seats", seat.eventId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].seatNumber").value(2));
        mvc.perform(post("/api/events/{id}/seats/initialize", seat.eventId())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(
                                new InitializeSeatsRequest(List.of(input(3)))))
                        .header("X-Dev-User", "attendee-1").header("X-Dev-Roles", "ATTENDEE"))
                .andExpect(status().isForbidden());
    }

    @Test
    void dynamoOutageLeavesThePostgresSeatAvailable() throws Exception {
        SeatHoldRequest seat = newSeat();
        when(dynamo.putItem(any(PutItemRequest.class))).thenThrow(SdkClientException.create("test outage"));
        mvc.perform(attendee("/api/seats/hold", "attendee-1", seat))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.correlationId").isString());
        mvc.perform(get("/api/events/{id}/seats", seat.eventId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("AVAILABLE"));
        assertThat(countHolds(seat)).isZero();
    }

    @Test
    void batchConfirmationRollsBackEarlierSeatsWhenAnyHoldFails() throws Exception {
        UUID eventId = UUID.randomUUID();
        initialize(eventId, List.of(input(1), input(2))).andExpect(status().isCreated());
        byte[] body = mvc.perform(get("/api/events/{id}/seats", eventId)).andReturn().getResponse().getContentAsByteArray();
        List<UUID> ids = java.util.Arrays.stream(json.readValue(body, SeatDto[].class)).map(SeatDto::id).sorted().toList();
        var first = new BatchSeatRequest.Hold(ids.getFirst(), UUID.randomUUID());
        var second = new BatchSeatRequest.Hold(ids.getLast(), UUID.randomUUID());
        var batch = new BatchSeatRequest(eventId, List.of(second, first));
        var firstRequest = new SeatHoldRequest(eventId, first.seatId(), first.holdId());
        var secondRequest = new SeatHoldRequest(eventId, second.seatId(), second.holdId());

        mvc.perform(attendee("/api/seats/hold", "attendee-1", firstRequest)).andExpect(status().isOk());
        mvc.perform(attendee("/api/seats/confirm-batch", "attendee-1", batch)).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT status FROM seats WHERE id = ?", String.class, first.seatId()))
                .isEqualTo("HELD");
        assertThat(dynamoItems).containsKey(key(firstRequest));

        mvc.perform(attendee("/api/seats/hold", "attendee-1", secondRequest)).andExpect(status().isOk());
        mvc.perform(attendee("/api/seats/confirm-batch", "attendee-1", batch)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("CONFIRMED")).andExpect(jsonPath("$[1].status").value("CONFIRMED"));
        mvc.perform(attendee("/api/seats/confirm-batch", "attendee-1", batch)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("CONFIRMED"));
        var inspection = new BatchSeatRequest.StatusRequest("attendee-1", batch);
        mvc.perform(post("/api/seats/booking-status").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(inspection))).andExpect(status().is4xxClientError());
        mvc.perform(post("/api/seats/booking-status").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Booking-Service-Token", "test-booking-token")
                        .content(json.writeValueAsBytes(inspection))).andExpect(status().isOk())
                .andExpect(content().json("\"CONFIRMED\""));
        assertThat(dynamoItems).doesNotContainKeys(key(firstRequest), key(secondRequest));
    }

    private SeatHoldRequest newSeat() throws Exception {
        UUID eventId = UUID.randomUUID();
        initialize(eventId, List.of(input(2))).andExpect(status().isCreated());
        byte[] seats = mvc.perform(get("/api/events/{id}/seats", eventId)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        return new SeatHoldRequest(eventId, json.readValue(seats, SeatDto[].class)[0].id(), UUID.randomUUID());
    }

    private ResultActions initialize(UUID eventId, List<SeatInput> seats) throws Exception {
        return mvc.perform(post("/api/events/{id}/seats/initialize", eventId).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(new InitializeSeatsRequest(seats)))
                .header("X-Dev-User", "organizer-1").header("X-Dev-Roles", "ORGANIZER"));
    }

    private MockHttpServletRequestBuilder attendee(String path, String user, Object request) throws Exception {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request))
                .header("X-Dev-User", user).header("X-Dev-Roles", "ATTENDEE");
    }

    private static SeatHoldRequest anotherHold(SeatHoldRequest other) {
        return new SeatHoldRequest(other.eventId(), other.seatId(), UUID.randomUUID());
    }

    private static SeatInput input(int number) {
        return new SeatInput("A", "B", number, new BigDecimal("24.00"));
    }

    private int countHolds(SeatHoldRequest request) {
        return jdbc.queryForObject("SELECT count(*) FROM seat_holds WHERE seat_id = ?", Integer.class, request.seatId());
    }

    private static String key(SeatHoldRequest request) {
        return request.eventId() + "#" + request.seatId();
    }

    private static <T> List<T> contend(ConcurrentAction<T> action) throws Exception {
        int participants = 20;
        try (var workers = Executors.newFixedThreadPool(participants)) {
            CountDownLatch ready = new CountDownLatch(participants);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<T>> requests = new ArrayList<>();
            for (int index = 0; index < participants; index++) {
                int participant = index;
                requests.add(workers.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Concurrent test did not start in time.");
                    }
                    return action.apply(participant);
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<T> result = new ArrayList<>();
            for (Future<T> request : requests) {
                result.add(request.get(15, TimeUnit.SECONDS));
            }
            return result;
        }
    }

    @FunctionalInterface
    private interface ConcurrentAction<T> {
        T apply(int index) throws Exception;
    }
}
