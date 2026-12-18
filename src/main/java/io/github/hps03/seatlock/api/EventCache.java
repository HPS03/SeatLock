package io.github.hps03.seatlock.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
class EventCache {
    private static final Logger log = LoggerFactory.getLogger(EventCache.class);
    private static final Duration TTL = Duration.ofMinutes(5);
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;

    EventCache(StringRedisTemplate redis, ObjectMapper json,
               @Value("${seatlock.cache.events.enabled:false}") boolean enabled) {
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
    }

    EventResponse get(long id, Supplier<EventResponse> load) {
        if (!enabled) {
            return load.get();
        }
        String key = "seatlock:event:v1:" + id;
        try {
            String value = redis.opsForValue().get(key);
            if (value != null) {
                EventResponse hit = json.readValue(value, EventResponse.class);
                if (hit != null && hit.id() == id) {
                    return hit;
                }
            }
        } catch (DataAccessException unavailable) {
            log.debug("Skipping Redis for event {}", id, unavailable);
            return load.get();
        } catch (JsonProcessingException malformed) {
            log.debug("Replacing invalid event cache entry {}", id);
        }

        // Missing events and database errors propagate without being cached.
        EventResponse event = load.get();
        try {
            redis.opsForValue().set(key, json.writeValueAsString(event), TTL);
        } catch (DataAccessException | JsonProcessingException failure) {
            log.debug("Could not cache event {}", id, failure);
        }
        return event;
    }
}
