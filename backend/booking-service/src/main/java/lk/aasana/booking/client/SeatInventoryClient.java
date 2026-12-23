package lk.aasana.booking.client;

import lk.aasana.common.web.CorrelationIdFilter;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.env.Environment;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

@Component
public class SeatInventoryClient {
    private static final String SERVICE = "seatInventory";
    private static final String BOOKING_STATUS_PATH = "/api/seats/booking-status";
    private static final String BOOKING_TOKEN_HEADER = "X-Booking-Service-Token";
    private static final ParameterizedTypeReference<List<Receipt>> RECEIPTS = new ParameterizedTypeReference<>() {};

    private final RestClient http;
    private final String bookingToken;
    private final boolean dev;

    public SeatInventoryClient(RestClient.Builder builder, Environment environment,
                               @Value("${aasana.booking.inventory-url}") String baseUrl,
                               @Value("${aasana.booking.inventory-token}") String bookingToken) {
        this.http = builder.clone().baseUrl(baseUrl).requestInterceptor(forwardCallerHeaders()).build();
        this.bookingToken = bookingToken;
        this.dev = environment.matchesProfiles("dev & !aws & !prod & !production");
        if (!dev) {
            Assert.hasText(bookingToken, "BOOKING_INVENTORY_TOKEN is required outside local development.");
        }
    }

    @CircuitBreaker(name = SERVICE)
    @Retry(name = SERVICE)
    public Receipt hold(SeatRequest request, Caller caller) {
        return invoke(() -> request("/api/seats/hold", request, caller, false).retrieve().body(Receipt.class));
    }

    @CircuitBreaker(name = SERVICE)
    @Retry(name = SERVICE)
    public List<Receipt> activeHolds(Batch booking, Caller caller) {
        return invoke(() -> request("/api/seats/holds/active", booking, caller, false).retrieve().body(RECEIPTS));
    }

    @CircuitBreaker(name = SERVICE)
    @Retry(name = SERVICE)
    public List<Receipt> confirm(Batch booking, Caller caller) {
        return invoke(() -> request("/api/seats/confirm-batch", booking, caller, true).retrieve().body(RECEIPTS));
    }

    @CircuitBreaker(name = SERVICE)
    @Retry(name = SERVICE)
    public Receipt release(SeatRequest request, Caller caller) {
        return invoke(() -> request("/api/seats/release", request, caller, false).retrieve().body(Receipt.class));
    }

    @CircuitBreaker(name = SERVICE)
    @Retry(name = SERVICE)
    public BatchStatus inspect(Batch booking, String attendeeId, String correlationId) {
        return invoke(() -> request(BOOKING_STATUS_PATH, new StatusRequest(attendeeId, booking),
                new Caller(null, correlationId), true).retrieve().body(BatchStatus.class));
    }

    public boolean supportsRecovery() {
        return StringUtils.hasText(bookingToken);
    }

    private RestClient.RequestBodySpec request(String path, Object body, Caller caller, boolean internal) {
        return http.post().uri(path).headers(headers -> {
            headers.set(CorrelationIdFilter.HEADER_NAME, caller.correlationId());
            if (dev && caller.attendeeId() != null) {
                headers.set("X-Dev-User", caller.attendeeId());
                headers.set("X-Dev-Roles", "ROLE_ATTENDEE");
            }
            if (internal && supportsRecovery()) {
                headers.set(BOOKING_TOKEN_HEADER, bookingToken);
            }
        }).body(body);
    }

    private static ClientHttpRequestInterceptor forwardCallerHeaders() {
        return (request, body, execution) -> {
            if (!request.getURI().getPath().endsWith(BOOKING_STATUS_PATH)) {
                if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
                    request.getHeaders().setBearerAuth(jwt.getToken().getTokenValue());
                }
                String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
                if (StringUtils.hasText(correlationId)) {
                    request.getHeaders().set(CorrelationIdFilter.HEADER_NAME, correlationId);
                }
            }
            return execution.execute(request, body);
        };
    }

    private <T> T invoke(Supplier<T> action) {
        try {
            T response = action.get();
            if (response == null) {
                throw new InventoryUnavailableException("Inventory returned an empty response.");
            }
            return response;
        } catch (RestClientResponseException exception) {
            int status = exception.getStatusCode().value();
            if (status == 404 || status == 409) {
                throw new InventoryRejectedException(status);
            }
            throw new InventoryUnavailableException("Inventory returned HTTP " + status, exception);
        } catch (RestClientException exception) {
            throw new InventoryUnavailableException("Inventory request failed.", exception);
        }
    }

    public record Caller(String attendeeId, String correlationId) {
    }

    public record Hold(UUID seatId, UUID holdId) {
    }

    public record SeatRequest(UUID eventId, UUID seatId, UUID holdId) {
    }

    public record Batch(UUID eventId, List<Hold> holds) {
    }

    private record StatusRequest(String attendeeId, Batch booking) {
    }

    public record Receipt(UUID holdId, UUID eventId, UUID seatId, String seatLabel, BigDecimal unitPrice,
                          Instant expiresAt, HoldState status) {
    }

    public enum HoldState {
        ACTIVE, CONFIRMED, RELEASED, EXPIRED
    }

    public enum BatchStatus {
        ACTIVE, CONFIRMED, UNAVAILABLE
    }
}
