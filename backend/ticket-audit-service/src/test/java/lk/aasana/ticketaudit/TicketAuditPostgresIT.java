package lk.aasana.ticketaudit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import lk.aasana.common.events.BookingConfirmedEvent;
import lk.aasana.common.events.BookingFailedEvent;
import lk.aasana.ticketaudit.consumer.BookingEventConsumer;
import lk.aasana.ticketaudit.consumer.InvalidBookingEventException;
import lk.aasana.ticketaudit.service.DlqReplayService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;
import software.amazon.awssdk.services.sqs.model.SqsException;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "JWT_ISSUER=https://issuer.example.test",
        "aasana.audit.replay-enabled=false", "spring.cloud.aws.region.static=us-east-1",
        "aasana.audit.booking-queue-url=" + TestQueues.BOOKING_QUEUE, "aasana.audit.dlq-url=" + TestQueues.DLQ
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestQueues.class)
@EnabledIf("postgresAvailable")
class TicketAuditPostgresIT {
    private static final String TEST_DB_URL = System.getenv("TICKET_TEST_DB_URL");
    private static final String SOURCE_ARN = "arn:aws:sqs:us-east-1:000000000000:booking-events-queue";
    private static PostgreSQLContainer<?> postgres;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private BookingEventConsumer consumer;
    @Autowired private DlqReplayService replay;
    @Autowired private TestQueues.Broker broker;
    @Autowired private SqsAsyncClient sqs;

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
            registry.add("spring.datasource.username", () -> System.getenv("TICKET_TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("TICKET_TEST_DB_PASSWORD", ""));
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

    @Test
    void listensForBookingEventsAcknowledgesDuplicateDeliveriesAndServesOwnerOnlyQr() throws Exception {
        var event = confirmation("qr-attendee");
        Message first = message(envelope(event), null);
        Message duplicate = message(envelope(event), null);
        broker.offer(TestQueues.BOOKING_QUEUE, first);
        broker.offer(TestQueues.BOOKING_QUEUE, duplicate);
        await().atMost(Duration.ofSeconds(10)).until(() -> broker.acknowledged(first) && broker.acknowledged(duplicate));
        assertThat(ticketCount(event.bookingId())).isOne();
        assertThat(count("SELECT count(*) FROM processed_events WHERE event_id = ?", event.messageId())).isOne();
        assertThat(count("SELECT count(*) FROM audit_logs WHERE event_id = ?", event.messageId())).isOne();

        byte[] listed = mvc.perform(user(get("/api/tickets/me"), event.attendeeId(), "ATTENDEE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].status").value("ISSUED")).andReturn().getResponse().getContentAsByteArray();
        var ticket = json.readTree(listed).path("content").get(0);
        String path = ticket.get("qrCodeUrl").asText();
        mvc.perform(user(get(path), "another-attendee", "ATTENDEE")).andExpect(status().isNotFound());
        byte[] png = mvc.perform(user(get(path), event.attendeeId(), "ATTENDEE"))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn().getResponse().getContentAsByteArray();
        var image = ImageIO.read(new ByteArrayInputStream(png));
        var barcode = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        assertThat(new MultiFormatReader().decode(barcode).getText()).isEqualTo(ticket.get("ticketCode").asText());
    }

    @Test
    void concurrentScansHaveOneWinnerAndOneAuditEntry() throws Exception {
        var event = confirmation("scanned-attendee");
        consumer.consume(message(envelope(event), null));
        UUID ticketId = jdbc.queryForObject("SELECT id FROM tickets WHERE booking_id = ?", UUID.class, event.bookingId());
        UUID code = jdbc.queryForObject("SELECT ticket_code FROM tickets WHERE id = ?", UUID.class, ticketId);
        mvc.perform(user(post("/api/tickets/{code}/check-in", code), event.attendeeId(), "ATTENDEE"))
                .andExpect(status().isForbidden());

        var start = new CountDownLatch(1);
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            var results = List.of("staff-1", "staff-2").stream().map(staff -> workers.submit(() -> {
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent check-ins did not start in time.");
                }
                return mvc.perform(user(post("/api/tickets/{code}/check-in", code), staff, "VENUE_STAFF"))
                        .andReturn().getResponse().getStatus();
            })).toList();
            start.countDown();
            assertThat(List.of(results.get(0).get(10, TimeUnit.SECONDS), results.get(1).get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        }
        mvc.perform(user(get("/api/audit/logs").param("aggregateId", ticketId.toString()), "admin", "ADMIN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].eventType").value("TicketCheckedIn"));
        mvc.perform(user(get("/api/audit/logs"), "staff-1", "VENUE_STAFF")).andExpect(status().isForbidden());
    }

    @Test
    void processingRollsBackOnAuditFailureAndAuditsFailedBookingsWithoutTickets() throws Exception {
        var confirms = confirmation("rollback-attendee");
        jdbc.update("""
                INSERT INTO audit_logs (id, event_id, event_type, aggregate_id, correlation_id, payload)
                VALUES (?, ?, 'TestFixture', ?, 'test', '{}'::jsonb)
                """, UUID.randomUUID(), confirms.messageId(), confirms.bookingId());
        Message confirmation = message(envelope(confirms), null);
        assertThatThrownBy(() -> consumer.consume(confirmation)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(ticketCount(confirms.bookingId())).isZero();
        assertThat(count("SELECT count(*) FROM processed_events WHERE event_id = ?", confirms.messageId())).isZero();

        var failed = new BookingFailedEvent(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "failed-attendee",
                "SEAT_UNAVAILABLE", "failed-correlation", Instant.now());
        consumer.consume(message(envelope(failed), null));
        assertThat(ticketCount(failed.bookingId())).isZero();
        assertThat(count("SELECT count(*) FROM audit_logs WHERE event_id = ?", failed.messageId())).isOne();
    }

    @Test
    void deadLetterListenerPreservesPoisonPayloadAndReplayRetriesTheSameBody() throws Exception {
        String body = "{ malformed booking";
        Message poison = message(body, "poison-trace");
        assertThatThrownBy(() -> consumer.consume(poison)).isInstanceOf(InvalidBookingEventException.class);
        broker.offer(TestQueues.DLQ, poison);
        await().atMost(Duration.ofSeconds(10)).until(() -> broker.acknowledged(poison));
        UUID id = jdbc.queryForObject("SELECT id FROM dlq_records WHERE sqs_message_id = ?", UUID.class, poison.messageId());
        assertThat(jdbc.queryForObject("SELECT original_topic FROM dlq_records WHERE id = ?", String.class, id))
                .isEqualTo(SOURCE_ARN);
        mvc.perform(user(get("/api/audit/dlq").param("status", "PENDING"), "admin", "ADMIN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].payload.body").value(body));
        mvc.perform(user(post("/api/audit/dlq/{id}/replay", id), "qr-attendee", "ATTENDEE"))
                .andExpect(status().isForbidden());
        mvc.perform(user(post("/api/audit/dlq/{id}/replay", id), "admin", "ADMIN"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("REPLAY_PENDING"));
        mvc.perform(user(post("/api/audit/dlq/{id}/replay", id), "admin", "ADMIN")).andExpect(status().isAccepted());
        assertThat(count("SELECT count(*) FROM audit_logs WHERE aggregate_id = ?", id)).isOne();

        when(sqs.sendMessage(any(SendMessageRequest.class)))
                .thenReturn(CompletableFuture.failedFuture(SqsException.builder().message("temporary outage").build()))
                .thenReturn(CompletableFuture.completedFuture(SendMessageResponse.builder().messageId("replayed-message").build()));
        assertThat(replay.publishNext()).isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM dlq_records WHERE id = ?", String.class, id))
                .isEqualTo("REPLAY_PENDING");
        jdbc.update("UPDATE dlq_records SET next_attempt_at = now() WHERE id = ?", id);
        assertThat(replay.publishNext()).isTrue();

        ArgumentCaptor<SendMessageRequest> requests = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqs, times(2)).sendMessage(requests.capture());
        assertThat(requests.getAllValues()).allSatisfy(sent -> {
            assertThat(sent.queueUrl()).isEqualTo(TestQueues.BOOKING_QUEUE);
            assertThat(sent.messageBody()).isEqualTo(body);
            assertThat(sent.messageAttributes().get("X-Correlation-Id").stringValue()).isEqualTo("poison-trace");
        });
        mvc.perform(user(post("/api/audit/dlq/{id}/replay", id), "admin", "ADMIN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REPLAYED"));
        assertThat(replay.publishNext()).isFalse();
    }

    private BookingConfirmedEvent confirmation(String attendee) {
        var seat = new BookingConfirmedEvent.Seat(UUID.randomUUID(), "A-1-42", new BigDecimal("28.50"));
        return new BookingConfirmedEvent(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), attendee,
                List.of(seat), seat.unitPrice(), "booking-trace", Instant.now());
    }

    private String envelope(Object event) throws Exception {
        return json.writeValueAsString(Map.of("source", "lk.aasana.booking", "id", UUID.randomUUID(),
                "detail-type", event.getClass().getSimpleName(), "detail", event));
    }

    private static Message message(String body, String correlation) {
        var builder = Message.builder().messageId(UUID.randomUUID().toString()).receiptHandle(UUID.randomUUID().toString())
                .body(body).attributes(Map.of(MessageSystemAttributeName.DEAD_LETTER_QUEUE_SOURCE_ARN, SOURCE_ARN));
        if (correlation != null) {
            builder.messageAttributes(Map.of("X-Correlation-Id",
                    MessageAttributeValue.builder().dataType("String").stringValue(correlation).build()));
        }
        return builder.build();
    }

    private int ticketCount(UUID bookingId) {
        return count("SELECT count(*) FROM tickets WHERE booking_id = ?", bookingId);
    }

    private int count(String query, UUID id) {
        return jdbc.queryForObject(query, Integer.class, id);
    }

    private static MockHttpServletRequestBuilder user(MockHttpServletRequestBuilder call, String identity, String role) {
        return call.header("X-Dev-User", identity).header("X-Dev-Roles", role);
    }
}
