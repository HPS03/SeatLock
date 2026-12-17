package io.github.hps03.seatlock.repository;

import io.github.hps03.seatlock.domain.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class BookingRepositoryTest {
    @Autowired AppUserRepository users;
    @Autowired VenueRepository venues;
    @Autowired EventRepository events;
    @Autowired SeatRepository seats;
    @Autowired BookingRepository bookings;

    @Test
    void cancelledBookingStaysInHistoryButNoLongerOccupiesTheSeat() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        AppUser user = users.save(new AppUser("customer@example.org", "test-hash"));
        Venue venue = venues.save(new Venue("Auditorium", "Gwalior"));
        Event show = events.save(new Event(venue, "Music night", now.plusSeconds(3600)));
        Seat seat = seats.save(new Seat(show, "A1", 25000));
        Booking first = bookings.save(new Booking(user, seat, now, seat.getPricePaise()));

        assertThat(bookings.findBySeat_IdAndCancelledAtIsNull(seat.getId())).contains(first);
        first.cancel(now.plusSeconds(60));
        bookings.flush();
        assertThat(bookings.findBySeat_IdAndCancelledAtIsNull(seat.getId())).isEmpty();

        Booking next = bookings.save(new Booking(user, seat, now.plusSeconds(120), 25000));
        assertThat(bookings.findBySeat_IdAndCancelledAtIsNull(seat.getId())).contains(next);
        assertThat(bookings.findByCustomer_IdOrderByBookedAtDescIdDesc(
                user.getId(), PageRequest.of(0, 10)).getContent()).containsExactly(next, first);
    }
}
