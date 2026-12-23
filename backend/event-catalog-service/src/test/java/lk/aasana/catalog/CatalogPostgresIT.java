package lk.aasana.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.catalog.dto.EventRequest;
import lk.aasana.catalog.dto.EventResponse;
import lk.aasana.catalog.dto.TierRequest;
import lk.aasana.catalog.dto.VenueRequest;
import lk.aasana.catalog.dto.VenueResponse;
import lk.aasana.catalog.entity.EventStatus;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "JWT_ISSUER=https://issuer.example.test")
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@EnabledIf("postgresAvailable")
class CatalogPostgresIT {
    private static final String TEST_DB_URL = System.getenv("CATALOG_TEST_DB_URL");
    private static final String ORGANIZER = "organizer-1";
    private static PostgreSQLContainer<?> postgres;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private StringRedisTemplate redis;

    static boolean postgresAvailable() {
        boolean available = TEST_DB_URL != null || DockerClientFactory.instance().isDockerAvailable();
        if (!available && Boolean.getBoolean("aasana.requirePostgresIT")) {
            throw new IllegalStateException("PostgreSQL integration tests require a test database or Docker.");
        }
        return available;
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        if (TEST_DB_URL != null) {
            registry.add("spring.datasource.url", () -> TEST_DB_URL);
            registry.add("spring.datasource.username", () -> System.getenv("CATALOG_TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("CATALOG_TEST_DB_PASSWORD", ""));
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
    void filtersAndPaginatesWholeEventsWithVenuesAndTicketTiers() throws Exception {
        VenueResponse venue = createVenue();
        EventResponse first = createEvent(event(venue.id(), "100% Live", "2030-06-01T18:00:00Z",
                EventStatus.PUBLISHED, List.of(tier(null, "General", "A"), tier(null, "VIP", "B"))));
        EventResponse second = createEvent(event(venue.id(), "100X Live", "2030-06-02T18:00:00Z",
                EventStatus.PUBLISHED, List.of()));
        createEvent(event(venue.id(), "Draft Live", "2030-06-03T18:00:00Z", EventStatus.DRAFT, List.of()));

        mvc.perform(get("/api/events").param("venueId", venue.id().toString()).param("status", "PUBLISHED")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(first.id().toString()))
                .andExpect(jsonPath("$.content[0].venue.id").value(venue.id().toString()))
                .andExpect(jsonPath("$.content[0].ticketTiers.length()").value(2));

        mvc.perform(get("/api/events").param("venueId", venue.id().toString()).param("status", "PUBLISHED")
                        .param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(second.id().toString()))
                .andExpect(jsonPath("$.content[0].ticketTiers").isEmpty());

        mvc.perform(get("/api/events").param("venueId", venue.id().toString()).param("status", "PUBLISHED")
                        .param("page", "4").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(2));

        mvc.perform(get("/api/events").param("venueId", venue.id().toString()).param("search", "100% LIVE")
                        .param("from", "2030-06-01T18:00:00Z").param("to", "2030-06-02T18:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(first.id().toString()));
    }

    @Test
    void filtersCatalogAndVenueResultsBeforePaging() throws Exception {
        String city = "Paging Test City " + UUID.randomUUID();
        VenueResponse firstVenue = json.readValue(send(asOrganizer(post("/api/venues"), ORGANIZER),
                new VenueRequest("A Hall", city, 300)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsByteArray(), VenueResponse.class);
        VenueResponse secondVenue = json.readValue(send(asOrganizer(post("/api/venues"), ORGANIZER),
                new VenueRequest("B Hall", city, 300)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsByteArray(), VenueResponse.class);
        createEvent(event(firstVenue.id(), "Drama", "2030-06-01T18:00:00Z", EventStatus.PUBLISHED, List.of()));
        createEvent(event(firstVenue.id(), "Football Live", "2030-06-02T18:00:00Z", EventStatus.PUBLISHED, List.of()));
        EventResponse second = createEvent(event(secondVenue.id(), "Rugby Live", "2030-06-03T18:00:00Z",
                EventStatus.PUBLISHED, List.of()));

        mvc.perform(get("/api/events").param("search", city).param("category", "SPORTS")
                        .param("status", "PUBLISHED").param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].id").value(second.id().toString()))
                .andExpect(jsonPath("$.content[0].category").value("SPORTS"));

        mvc.perform(get("/api/venues").param("search", city).param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].id").value(secondVenue.id().toString()));
    }

    @Test
    void enforcesOwnershipAndUpdatesNestedTiersWithPostCommitCacheEviction() throws Exception {
        VenueResponse venue = createVenue();
        EventRequest request = event(venue.id(), "Festival", "2030-06-01T18:00:00Z",
                EventStatus.PUBLISHED, List.of(tier(null, "General", "A"), tier(null, "VIP", "B")));
        EventResponse created = createEvent(request);
        String eventPath = "/api/events/" + created.id();
        UUID retainedTierId = created.ticketTiers().getFirst().id();

        mvc.perform(delete(eventPath).header("X-Correlation-Id", "missing-auth"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.correlationId").value("missing-auth"));
        mvc.perform(delete(eventPath).header("X-Dev-User", "attendee-1").header("X-Dev-Roles", "ATTENDEE"))
                .andExpect(status().isForbidden());
        mvc.perform(asOrganizer(delete(eventPath), "organizer-2"))
                .andExpect(status().isForbidden());

        EventRequest invalid = event(venue.id(), "Rollback", "2030-06-01T18:00:00Z", EventStatus.PUBLISHED,
                List.of(tier(retainedTierId, "Should roll back", "A"), tier(retainedTierId, "Duplicate", "B")));
        send(asOrganizer(put(eventPath), ORGANIZER), invalid).andExpect(status().isBadRequest());
        verify(redis, never()).delete(anyCollection());

        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("offline"));
        mvc.perform(get(eventPath))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Festival"))
                .andExpect(jsonPath("$.ticketTiers[0].name").value("General"));

        EventRequest updated = event(venue.id(), "Updated festival", "2030-06-01T18:00:00Z", EventStatus.PUBLISHED,
                List.of(tier(retainedTierId, "Updated general", "A"), tier(null, "Balcony", "C")));
        EventResponse result = json.readValue(send(asOrganizer(put(eventPath), ORGANIZER), updated)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(), EventResponse.class);
        assertThat(result.ticketTiers()).hasSize(2)
                .anySatisfy(tier -> {
                    assertThat(tier.id()).isEqualTo(retainedTierId);
                    assertThat(tier.name()).isEqualTo("Updated general");
                })
                .anySatisfy(tier -> {
                    assertThat(tier.id()).isNotNull();
                    assertThat(tier.name()).isEqualTo("Balcony");
                });

        String venuePath = "/api/venues/" + venue.id();
        send(asOrganizer(put(venuePath), ORGANIZER), new VenueRequest("Renamed Hall", "Colombo", 400))
                .andExpect(status().isOk());
        mvc.perform(get(eventPath)).andExpect(status().isOk())
                .andExpect(jsonPath("$.venue.name").value("Renamed Hall"));
        mvc.perform(asOrganizer(delete(venuePath), ORGANIZER)).andExpect(status().isConflict());
        mvc.perform(asOrganizer(delete(eventPath), ORGANIZER)).andExpect(status().isNoContent());
        mvc.perform(get(eventPath)).andExpect(status().isNotFound());
        mvc.perform(asOrganizer(delete(venuePath), ORGANIZER)).andExpect(status().isNoContent());

        Collection<String> keys = List.of("event:" + created.id());
        verify(redis, times(3)).delete(keys);
    }

    @Test
    void exposesPublicHealthAndOpenApiDuringRedisFailure() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/events'].get").exists());
        mvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
    }

    private VenueResponse createVenue() throws Exception {
        return json.readValue(send(asOrganizer(post("/api/venues"), ORGANIZER),
                new VenueRequest("Main Hall", "Colombo", 300)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray(), VenueResponse.class);
    }

    private EventResponse createEvent(EventRequest request) throws Exception {
        return json.readValue(send(asOrganizer(post("/api/events"), ORGANIZER), request)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray(), EventResponse.class);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)));
    }

    private static MockHttpServletRequestBuilder asOrganizer(MockHttpServletRequestBuilder request, String user) {
        return request.header("X-Dev-User", user).header("X-Dev-Roles", "ROLE_ORGANIZER");
    }

    private static EventRequest event(UUID venueId, String title, String date, EventStatus status,
                                      List<TierRequest> tiers) {
        return new EventRequest(venueId, title, null, Instant.parse(date), status, tiers);
    }

    private static TierRequest tier(UUID id, String name, String section) {
        return new TierRequest(id, name, new BigDecimal("35.00"), section);
    }
}
