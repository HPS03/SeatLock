package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.events.BookingOutbox;
import io.github.hps03.seatlock.domain.AppUser;
import io.github.hps03.seatlock.domain.Booking;
import io.github.hps03.seatlock.domain.PriceBreakdown;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import io.github.hps03.seatlock.repository.AppUserRepository;
import io.github.hps03.seatlock.repository.BookingRepository;
import io.github.hps03.seatlock.repository.SeatRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {
    private final AppUserRepository users;
    private final SeatRepository seats;
    private final BookingRepository bookings;

    private final PricingService pricing;
    private final BookingOutbox outbox;
    private final ApplicationEventPublisher events;

    public BookingService(AppUserRepository users, SeatRepository seats, BookingRepository bookings,
                          PricingService pricing, BookingOutbox outbox, ApplicationEventPublisher events) {
        this.events = events;
        this.outbox = outbox;
        this.pricing = pricing;
        this.users = users;
        this.seats = seats;
        this.bookings = bookings;
    }

    private AppUser customer(String email) {
        return users.findByEmail(email).orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public PriceBreakdown quote(long seatId) {
        var seat = seats.findById(seatId).orElseThrow(ResourceNotFoundException::new);
        return pricing.quote(seat.getPricePaise());
    }

    @Transactional(timeout = 5)
    public BookingResponse confirm(long seatId, String email, Long expectedTotalPaise) {
        var user = customer(email);
        var seat = seats.findForUpdate(seatId).orElseThrow(ResourceNotFoundException::new);
        var active = bookings.findBySeat_IdAndCancelledAtIsNull(seatId);
        if (active.isPresent()) {
            // A retry after a lost response should return the original receipt.
            return active.filter(b -> b.getCustomer().getId().equals(user.getId()))
                    .map(BookingResponse::from).orElseThrow(SeatUnavailableException::new);
        }

        var price = pricing.quote(seat.getPricePaise());
        if (!price.accepts(expectedTotalPaise)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Review the current price before confirming");
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!seat.consumeHold(user.getId(), now)) {
            throw new SeatUnavailableException();
        }
        var booking = new Booking(user, seat, now, price);
        var receipt = BookingResponse.from(bookings.saveAndFlush(booking));
        outbox.enqueue(receipt);
        events.publishEvent(receipt);
        return receipt;
    }

    @Transactional(readOnly = true)
    public Page<BookingResponse> history(String email, int page, int size) {
        return bookings.findByCustomer_IdOrderByBookedAtDescIdDesc(
                customer(email).getId(), PageRequest.of(page, size)).map(BookingResponse::from);
    }
}
