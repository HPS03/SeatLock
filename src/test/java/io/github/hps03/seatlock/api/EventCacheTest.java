package io.github.hps03.seatlock.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventCacheTest {
    private static final String KEY = "seatlock:event:v1:7";
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final EventResponse event = new EventResponse(7, "Show", Instant.EPOCH, 1, "Hall", "Gwalior");
    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> values;

    @Test
    void disabledCacheSkipsRedis() {
        assertSame(event, new EventCache(redis, json, false).get(7, () -> event));
        verifyNoInteractions(redis);
    }

    @Test
    void hitSkipsDatabase() throws Exception {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(KEY)).thenReturn(json.writeValueAsString(event));
        assertEquals(event, new EventCache(redis, json, true).get(7, () -> fail("Unexpected database read")));
    }

    @Test
    void missAndBrokenJsonAreReplacedWithExpiringEntries() throws Exception {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(KEY)).thenReturn(null, "{");
        var cache = new EventCache(redis, json, true);
        assertSame(event, cache.get(7, () -> event));
        assertSame(event, cache.get(7, () -> event));
        verify(values, times(2)).set(KEY, json.writeValueAsString(event), Duration.ofMinutes(5));
    }

    @Test
    void readFailureFallsBackToDatabase() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(KEY)).thenThrow(new RedisConnectionFailureException("offline"));
        assertSame(event, new EventCache(redis, json, true).get(7, () -> event));
        verify(redis, times(1)).opsForValue();
    }

    @Test
    void writeFailureStillReturnsEvent() {
        when(redis.opsForValue()).thenReturn(values);
        doThrow(new RedisConnectionFailureException("offline"))
                .when(values).set(eq(KEY), anyString(), any(Duration.class));
        assertSame(event, new EventCache(redis, json, true).get(7, () -> event));
    }

    @Test
    void missingEventIsNotCached() {
        when(redis.opsForValue()).thenReturn(values);
        var cache = new EventCache(redis, json, true);
        assertThrows(ResourceNotFoundException.class, () -> cache.get(7, () -> {
            throw new ResourceNotFoundException();
        }));
        verify(values).get(KEY);
        verifyNoMoreInteractions(values);
    }
}
