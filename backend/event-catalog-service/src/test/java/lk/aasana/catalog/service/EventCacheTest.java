package lk.aasana.catalog.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import lk.aasana.catalog.dto.EventResponse;
import lk.aasana.catalog.dto.VenueResponse;
import lk.aasana.catalog.entity.EventStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventCacheTest {
    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> values;

    @Mock
    private Supplier<EventResponse> database;

    private final ObjectMapper json = JsonMapper.builder().findAndAddModules().build();
    private final EventResponse event = new EventResponse(UUID.randomUUID(),
            new VenueResponse(UUID.randomUUID(), "Main Hall", "Colombo", 300), "Live", null,
            Instant.parse("2030-01-12T15:00:00Z"), EventStatus.PUBLISHED, "organizer-1",
            Instant.parse("2030-01-01T00:00:00Z"), List.of());
    private final String key = "event:" + event.id();
    private EventCache cache;

    @BeforeEach
    void setUp() {
        cache = new EventCache(redis, json);
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void returnsCachedDetailsWithoutQueryingPostgres() throws Exception {
        when(values.get(key)).thenReturn(json.writeValueAsString(event));

        assertThat(cache.getOrLoad(event.id(), database)).isEqualTo(event);

        verifyNoInteractions(database);
    }

    @Test
    void sendsTheClaimTokenAndJitteredExpiryWhenPopulatingTheCache() throws Exception {
        when(values.setIfAbsent(eq(key), anyString(), eq(Duration.ofSeconds(10)))).thenReturn(true);
        when(database.get()).thenReturn(event);

        assertThat(cache.getOrLoad(event.id(), database)).isEqualTo(event);

        ArgumentCaptor<String> claim = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> ttl = ArgumentCaptor.forClass(String.class);
        verify(values).setIfAbsent(eq(key), claim.capture(), eq(Duration.ofSeconds(10)));
        verify(redis).execute(ArgumentMatchers.<RedisScript<Long>>any(), eq(List.of(key)), eq(claim.getValue()),
                eq(json.writeValueAsString(event)), ttl.capture());
        assertThat(Integer.parseInt(ttl.getValue())).isBetween(300, 330);
    }

    @Test
    void fallsBackToPostgresWhenRedisIsUnreachable() {
        when(values.get(key)).thenThrow(new RedisConnectionFailureException("offline"));
        when(database.get()).thenReturn(event);

        assertThat(cache.getOrLoad(event.id(), database)).isEqualTo(event);

        verify(database).get();
        verify(values, never()).setIfAbsent(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void servesPostgresResultWhenAnotherReaderOwnsTheCacheClaim() {
        when(values.get(key)).thenReturn("loading:another-request");
        when(database.get()).thenReturn(event);

        assertThat(cache.getOrLoad(event.id(), database)).isEqualTo(event);

        verify(values, never()).setIfAbsent(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void fallsBackToPostgresForMalformedCachedJson() {
        when(values.get(key)).thenReturn("{invalid");
        when(database.get()).thenReturn(event);

        assertThat(cache.getOrLoad(event.id(), database)).isEqualTo(event);
        verify(database).get();
    }

    @Test
    void returnsTheDatabaseResultEvenWhenRedisFailsDuringPopulation() {
        when(values.setIfAbsent(eq(key), anyString(), any(Duration.class))).thenReturn(true);
        when(redis.execute(ArgumentMatchers.<RedisScript<Long>>any(), eq(List.of(key)),
                anyString(), anyString(), anyString())).thenThrow(new RedisConnectionFailureException("cache write failed"));
        when(database.get()).thenReturn(event);

        assertThat(cache.getOrLoad(event.id(), database)).isEqualTo(event);
    }
}
