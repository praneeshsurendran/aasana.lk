package lk.aasana.booking.client;

import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import lk.aasana.common.web.CorrelationIdFilter;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Component
public class EventCatalogClient {
    private final RestClient catalog;
    private final String baseUrl;

    public EventCatalogClient(RestClient.Builder builder, @Value("${aasana.booking.catalog-url}") String baseUrl) {
        this.baseUrl = baseUrl;
        this.catalog = builder.clone().baseUrl(baseUrl).build();
    }

    public EventOwner event(UUID eventId) {
        if (!StringUtils.hasText(baseUrl)) {
            throw unavailable(null);
        }
        try {
            EventOwner event = catalog.get().uri("/api/events/{id}", eventId).headers(headers -> {
                String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
                if (StringUtils.hasText(correlationId)) {
                    headers.set(CorrelationIdFilter.HEADER_NAME, correlationId);
                }
            }).retrieve().body(EventOwner.class);
            if (event == null || !eventId.equals(event.id()) || !StringUtils.hasText(event.organizerId())) {
                throw unavailable(null);
            }
            return event;
        } catch (RestClientResponseException response) {
            if (response.getStatusCode().value() == 404) {
                throw new ResourceNotFoundException("Event was not found.");
            }
            throw unavailable(response);
        } catch (RestClientException failure) {
            throw unavailable(failure);
        }
    }

    private static ResponseStatusException unavailable(Throwable cause) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Event catalog is unavailable.", cause);
    }

    public record EventOwner(UUID id, String title, String organizerId) {}
}
