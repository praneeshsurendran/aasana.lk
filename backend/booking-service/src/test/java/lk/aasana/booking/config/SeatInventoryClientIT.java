package lk.aasana.booking.config;

import lk.aasana.booking.client.InventoryRejectedException;
import lk.aasana.booking.client.SeatInventoryClient;
import lk.aasana.booking.client.SeatInventoryClient.Caller;
import lk.aasana.booking.client.SeatInventoryClient.HoldState;
import lk.aasana.booking.client.SeatInventoryClient.SeatRequest;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration;
import lk.aasana.common.web.CorrelationIdFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@SpringBootTest(classes = SeatInventoryClientIT.ClientContext.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "aasana.booking.inventory-url=http://inventory.test")
@ActiveProfiles("dev")
class SeatInventoryClientIT {
    private static final String HOLD_URL = "http://inventory.test/api/seats/hold";
    private final SeatRequest request = new SeatRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    private final Caller caller = new Caller("attendee", "fallback-correlation");
    @Autowired
    private SeatInventoryClient client;
    @Autowired
    private HttpFixture http;
    @Autowired
    private CircuitBreakerRegistry breakers;

    @AfterEach
    void reset() {
        MDC.remove(CorrelationIdFilter.MDC_KEY);
        SecurityContextHolder.clearContext();
        http.server().verify();
        http.server().reset();
        breakers.circuitBreaker("seatInventory").reset();
    }

    @Test
    void makesThreeAttemptsForTransientErrorsAndForwardsRequestHeaders() {
        Jwt jwt = Jwt.withTokenValue("example").header("alg", "RS256").subject("attendee").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        MDC.put(CorrelationIdFilter.MDC_KEY, "booking-test");
        http.server().expect(ExpectedCount.times(2), requestTo(HOLD_URL))
                .andExpect(header("Authorization", "Bearer example"))
                .andExpect(header("X-Correlation-Id", "booking-test"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        http.server().expect(requestTo(HOLD_URL))
                .andRespond(withSuccess("""
                        {"eventId":"%s","seatId":"%s","holdId":"%s","seatLabel":"A-1-7",
                         "unitPrice":24.25,"expiresAt":"2030-01-01T00:00:00Z","status":"ACTIVE"}
                        """.formatted(request.eventId(), request.seatId(), request.holdId()), MediaType.APPLICATION_JSON));

        assertThat(client.hold(request, caller).status()).isEqualTo(HoldState.ACTIVE);
        assertThat(breakers.circuitBreaker("seatInventory").getCircuitBreakerConfig().getSlidingWindowSize()).isEqualTo(20);
    }

    @Test
    void businessConflictsDoNotRetryOrCountAsCircuitFailures() {
        http.server().expect(requestTo(HOLD_URL)).andRespond(withStatus(HttpStatus.CONFLICT));

        assertThatThrownBy(() -> client.hold(request, caller)).isInstanceOf(InventoryRejectedException.class);
        assertThat(breakers.circuitBreaker("seatInventory").getMetrics().getNumberOfFailedCalls()).isZero();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    @Import({SeatInventoryClient.class, RetryAutoConfiguration.class, CircuitBreakerAutoConfiguration.class,
            RestClientConfig.class})
    static class ClientContext {
        @Bean
        HttpFixture httpFixture() {
            RestClient.Builder builder = RestClient.builder();
            return new HttpFixture(builder, MockRestServiceServer.bindTo(builder).build());
        }

        @Bean
        RestClient.Builder restClientBuilder(HttpFixture fixture) {
            return fixture.builder();
        }
    }

    record HttpFixture(RestClient.Builder builder, MockRestServiceServer server) {
    }
}
