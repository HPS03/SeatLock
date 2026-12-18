package io.github.hps03.seatlock.locking;

import io.github.hps03.seatlock.api.SeatUnavailableException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class SeatLock {
    private static final Logger log = LoggerFactory.getLogger(SeatLock.class);
    private static final Duration LEASE = Duration.ofSeconds(10);
    static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    public SeatLock(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Call outside the transaction. The callback must commit before it returns. */
    public <T> T withLock(long seatId, Supplier<T> work) {
        if (seatId <= 0) {
            throw new IllegalArgumentException("Seat ID must be positive");
        }
        String key = "seatlock:lock:seat:" + seatId;
        String token = UUID.randomUUID().toString();
        Boolean acquired;
        try {
            acquired = redis.opsForValue().setIfAbsent(key, token, LEASE);
        } catch (DataAccessException failure) {
            throw new LockServiceUnavailableException(failure);
        }
        if (acquired == null) {
            throw new LockServiceUnavailableException();
        }
        if (!acquired) {
            throw new SeatUnavailableException();
        }

        try {
            return work.get();
        } finally {
            try {
                Long removed = redis.execute(RELEASE, List.of(key), token);
                if (!Long.valueOf(1).equals(removed)) {
                    log.warn("Lock ownership expired or changed for seat {}", seatId);
                }
            } catch (DataAccessException failure) {
                // A committed operation must not appear to fail because cleanup failed.
                log.warn("Redis release failed for seat {}, awaiting expiry", seatId, failure);
            }
        }
    }
}
