package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.*;
import io.github.hps03.seatlock.repository.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:holds;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class HoldServiceTest {
    @Autowired AppUserRepository users;
    @Autowired VenueRepository venues;
    @Autowired EventRepository events;
    @Autowired SeatRepository seats;
    @Autowired BookingRepository bookings;
    @Autowired HoldService service;

    @Test
    void committedHoldChangesAvailabilityAndExcludesOtherCustomers() {
        var first = users.save(new AppUser("first@example.org", "test"));
        var second = users.save(new AppUser("second@example.org", "test"));
        var venue = venues.save(new Venue("Hall", "Gwalior"));
        var now = Instant.now();
        var event = events.save(new Event(venue, "Show", now.plusSeconds(3600)));
        var seat = seats.save(new Seat(event, "A1", 5000));
        var hold = service.reserve(seat.getId(), first.getEmail());

        assertEquals(hold, service.reserve(seat.getId(), first.getEmail()));
        assertThrows(SeatUnavailableException.class,
                () -> service.reserve(seat.getId(), second.getEmail()));
        assertFalse(seats.availability(event.getId(), Instant.now()).getFirst().getAvailable());
        assertTrue(seats.availability(event.getId(), hold.expiresAt()).getFirst().getAvailable());

        var sold = seats.save(new Seat(event, "B1", 5000));
        bookings.save(new Booking(first, sold, now, 5000));
        assertThrows(SeatUnavailableException.class,
                () -> service.reserve(sold.getId(), second.getEmail()));
    }
}
