package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.repository.AppUserRepository;
import io.github.hps03.seatlock.repository.BookingRepository;
import io.github.hps03.seatlock.repository.SeatRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HoldService {
    private final SeatRepository seats;
    private final BookingRepository bookings;
    private final AppUserRepository users;

    public HoldService(SeatRepository seats, BookingRepository bookings, AppUserRepository users) {
        this.seats = seats;
        this.bookings = bookings;
        this.users = users;
    }

    public record Hold(long seatId, Instant expiresAt) {}

    @Transactional(timeout = 5)
    public Hold reserve(long seatId, String email) {
        var customer = users.findByEmail(email).orElseThrow(ResourceNotFoundException::new);
        var seat = seats.findForUpdate(seatId).orElseThrow(ResourceNotFoundException::new);
        if (bookings.findBySeat_IdAndCancelledAtIsNull(seatId).isPresent()) {
            throw new SeatUnavailableException();
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Instant expiry = seat.tryHold(customer.getId(), now).orElseThrow(SeatUnavailableException::new);
        return new Hold(seatId, expiry);
    }
}
