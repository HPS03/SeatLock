package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.*;
import io.github.hps03.seatlock.repository.*;
import java.time.Instant;
import io.micrometer.core.instrument.MeterRegistry;
import io.github.hps03.seatlock.events.BookingOutbox;
import io.github.hps03.seatlock.events.BookingPublisher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:confirmation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "seatlock.booking.fee-paise=500",
    "seatlock.kafka.enabled=true",
    "spring.kafka.listener.auto-startup=false"
})
class BookingServiceTest {
    @MockitoBean BookingPublisher publisher;
    @Autowired MeterRegistry metrics;
    @Autowired BookingOutbox outbox;
    @Autowired BookingService bookings;
    @Autowired HoldService holds;
    @Autowired AppUserRepository users;
    @Autowired VenueRepository venues;
    @Autowired EventRepository events;
    @Autowired SeatRepository seats;

    @Test
    @Sql("file:db/006_booking_outbox.sql")
    void onlyOwnerCanConfirmAndRetriesReturnOneReceipt() {
        var owner = users.save(new AppUser("owner@example.org", "test")).getEmail();
        var other = users.save(new AppUser("other@example.org", "test")).getEmail();
        var venue = venues.save(new Venue("Hall", "Gwalior"));
        var event = events.save(new Event(venue, "Show", Instant.now().plusSeconds(3600)));
        long id = seats.save(new Seat(event, "A1", 12500)).getId();

        assertThrows(SeatUnavailableException.class, () -> bookings.confirm(id, owner, 13000L));
        holds.reserve(id, owner);
        assertThrows(SeatUnavailableException.class, () -> bookings.confirm(id, other, 13000L));
        var quote = bookings.quote(id);
        assertEquals(12500L, quote.basePaise());
        assertEquals(500L, quote.feePaise());
        assertEquals(13000L, quote.totalPaise());
        var conflict = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> bookings.confirm(id, owner, 12500L));
        assertEquals(409, conflict.getStatusCode().value());
        assertTrue(outbox.pending().isEmpty());
        var counter = metrics.get("seatlock.bookings.confirmed").counter();
        double before = counter.count();
        var receipt = bookings.confirm(id, owner, 13000L);
        assertEquals(13000L, receipt.amountPaise());
        assertEquals(quote, receipt.price());
        assertEquals(receipt, bookings.confirm(id, owner, 13000L));
        assertEquals(before + 1.0, counter.count());
        assertEquals(1, outbox.pending().size());
        assertEquals(receipt.id(), outbox.pending().getFirst().bookingId());
        assertThrows(SeatUnavailableException.class, () -> bookings.confirm(id, other, 13000L));
        assertThrows(SeatUnavailableException.class, () -> holds.reserve(id, other));
        assertEquals(1L, bookings.history(owner, 0, 20).getTotalElements());
        assertEquals(receipt, bookings.history(owner, 0, 20).getContent().getFirst());
        assertTrue(bookings.history(other, 0, 20).isEmpty());
    }

    @Test
    void deadlineIsExclusiveAndOnlyOneConsumptionSucceeds() {
        var now = Instant.EPOCH;
        var event = new Event(new Venue("Hall", "Gwalior"), "Show", now.plusSeconds(3600));
        var seat = new Seat(event, "B1", 100);
        var expiry = seat.tryHold(1, now).orElseThrow();
        assertFalse(seat.consumeHold(1, expiry));
        seat.tryHold(2, expiry).orElseThrow();
        assertFalse(seat.consumeHold(1, expiry));
        assertTrue(seat.consumeHold(2, expiry));
        assertFalse(seat.consumeHold(2, expiry));
    }
}
