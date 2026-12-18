package io.github.hps03.seatlock.locking;

import io.github.hps03.seatlock.api.SeatUnavailableException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SeatLockTest {
    private static final String KEY = "seatlock:lock:seat:7";
    private static final Duration TTL = Duration.ofSeconds(10);
    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> values;
    private SeatLock lock;

    @BeforeEach
    void setup() {
        when(redis.opsForValue()).thenReturn(values);
        lock = new SeatLock(redis);
    }

    @Test
    void competingRequestCannotRunOrReleaseTheOwnersLock() {
        when(values.setIfAbsent(eq(KEY), anyString(), eq(TTL))).thenReturn(true, false);
        when(redis.execute(eq(SeatLock.RELEASE), eq(List.of(KEY)), anyString())).thenReturn(1L);
        String result = lock.withLock(7, () -> {
            assertThrows(SeatUnavailableException.class,
                    () -> lock.withLock(7, () -> fail("Contender entered")));
            return "done";
        });
        assertEquals("done", result);
        var tokens = ArgumentCaptor.forClass(String.class);
        verify(values, times(2)).setIfAbsent(eq(KEY), tokens.capture(), eq(TTL));
        var attempts = tokens.getAllValues();
        assertNotEquals(attempts.get(0), attempts.get(1));
        verify(redis).execute(SeatLock.RELEASE, List.of(KEY), attempts.get(0));
        verify(redis, never()).execute(SeatLock.RELEASE, List.of(KEY), attempts.get(1));
    }

    @Test
    void callbackFailureStillReleases() {
        when(values.setIfAbsent(eq(KEY), anyString(), eq(TTL))).thenReturn(true);
        var failure = new IllegalStateException("rollback");
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> lock.withLock(7, () -> { throw failure; })));
        verify(redis).execute(eq(SeatLock.RELEASE), eq(List.of(KEY)), anyString());
    }

    @Test
    void uncertainAcquisitionFailsClosed() {
        when(values.setIfAbsent(eq(KEY), anyString(), eq(TTL)))
                .thenReturn(null).thenThrow(new RedisConnectionFailureException("offline"));
        for (int i = 0; i < 2; i++) {
            assertThrows(LockServiceUnavailableException.class,
                    () -> lock.withLock(7, () -> fail("Ran without a lock")));
        }
        verify(redis, times(2)).opsForValue();
        verifyNoMoreInteractions(redis);
    }

    @Test
    void expiredLeaseAndRedisCleanupFailurePreserveResult() {
        when(values.setIfAbsent(eq(KEY), anyString(), eq(TTL))).thenReturn(true);
        when(redis.execute(eq(SeatLock.RELEASE), eq(List.of(KEY)), anyString()))
                .thenReturn(0L).thenThrow(new RedisConnectionFailureException("offline"));
        assertEquals("first", lock.withLock(7, () -> "first"));
        assertEquals("second", lock.withLock(7, () -> "second"));
    }
}
