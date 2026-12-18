package io.github.hps03.seatlock.domain;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SeatHoldTest {
    private final Instant now = Instant.parse("2030-01-01T12:00:00Z");

    private Seat seatStartingIn(long seconds) {
        var venue = new Venue("Hall", "Gwalior");
        return new Seat(new Event(venue, "Show", now.plusSeconds(seconds)), "A1", 5000);
    }

    @Test
    void retryKeepsDeadlineAndCompetitorMustWaitUntilExpiry() {
        var seat = seatStartingIn(3600);
        assertEquals(now.plusSeconds(300), seat.tryHold(1, now).orElseThrow());
        assertEquals(now.plusSeconds(300), seat.tryHold(1, now.plusSeconds(90)).orElseThrow());
        assertTrue(seat.tryHold(2, now.plusSeconds(299)).isEmpty());
        assertEquals(now.plusSeconds(600), seat.tryHold(2, now.plusSeconds(300)).orElseThrow());
    }

    @Test
    void holdNeverExtendsBeyondEventStart() {
        var seat = seatStartingIn(20);
        assertEquals(now.plusSeconds(20), seat.tryHold(1, now).orElseThrow());
        assertTrue(seat.tryHold(1, now.plusSeconds(20)).isEmpty());
        assertTrue(seat.tryHold(2, now.plusSeconds(21)).isEmpty());
    }
}
