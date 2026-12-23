package lk.aasana.catalog.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.catalog.dto.EventResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

@Component
public class EventCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(EventCache.class);
    private static final String CLAIM_PREFIX = "loading:";
    private static final Duration CLAIM_TTL = Duration.ofSeconds(10);
    private static final RedisScript<Long> STORE_IF_CLAIMED = RedisScript.of("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[3])
                return 1
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public EventCache(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    public EventResponse getOrLoad(UUID eventId, Supplier<EventResponse> loadFromDatabase) {
        String key = key(eventId);
        String claim = null;
        try {
            String cached = redis.opsForValue().get(key);
            if (cached == null) {
                String token = CLAIM_PREFIX + UUID.randomUUID();
                if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, token, CLAIM_TTL))) {
                    claim = token;
                }
            } else if (!cached.startsWith(CLAIM_PREFIX)) {
                EventResponse cachedEvent = json.readValue(cached, EventResponse.class);
                if (cachedEvent != null && eventId.equals(cachedEvent.id())) {
                    return cachedEvent;
                }
                LOGGER.warn("Catalog cache returned an invalid entry for event {}", eventId);
            }
        } catch (DataAccessException | JsonProcessingException exception) {
            LOGGER.warn("Could not read catalog cache for event {} ({})", eventId,
                    exception.getClass().getSimpleName());
        }

        EventResponse response = loadFromDatabase.get();
        if (claim != null) {
            store(eventId, key, claim, response);
        }
        return response;
    }

    private void store(UUID eventId, String key, String claim, EventResponse response) {
        try {
            // An invalidation can remove the claim while PostgreSQL is serving the cache miss.
            String ttlSeconds = Integer.toString(300 + ThreadLocalRandom.current().nextInt(31));
            redis.execute(STORE_IF_CLAIMED, List.of(key), claim, json.writeValueAsString(response), ttlSeconds);
        } catch (DataAccessException | JsonProcessingException exception) {
            LOGGER.warn("Could not populate catalog cache for event {} ({})", eventId,
                    exception.getClass().getSimpleName());
        }
    }

    @TransactionalEventListener
    public void evict(Invalidation invalidation) {
        if (invalidation.eventIds().isEmpty()) {
            return;
        }
        try {
            redis.delete(invalidation.eventIds().stream().map(EventCache::key).toList());
        } catch (DataAccessException exception) {
            LOGGER.warn("Could not evict {} catalog cache entries after commit ({})",
                    invalidation.eventIds().size(), exception.getClass().getSimpleName());
        }
    }

    private static String key(UUID eventId) {
        return "event:" + eventId;
    }

    public record Invalidation(List<UUID> eventIds) {
        public Invalidation {
            eventIds = List.copyOf(eventIds);
        }
    }
}
