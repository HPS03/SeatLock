package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.Booking;
import io.github.hps03.seatlock.repository.BookingRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.security.Principal;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/bookings/{id}/demo-payment")
@ConditionalOnProperty(name = "seatlock.demo-payments.enabled", havingValue = "true")
public class DemoPaymentController {
    private final BookingRepository bookings;

    public DemoPaymentController(BookingRepository bookings) {
        this.bookings = bookings;
    }

    public enum Scenario { APPROVE, DECLINE }
    public record Attempt(@NotNull Scenario scenario, @NotNull @Positive Long expectedAmountPaise) {}
    public record Result(long bookingId, long amountPaise, Booking.PaymentStatus status) {
        static Result from(Booking booking) {
            return new Result(booking.getId(), booking.getAmountPaise(), booking.getPaymentStatus());
        }
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Result status(@PathVariable long id, Principal principal) {
        return bookings.findByIdAndCustomer_Email(id, principal.getName())
                .map(Result::from).orElseThrow(ResourceNotFoundException::new);
    }

    @PostMapping
    @Transactional(timeout = 5)
    public Result simulate(@PathVariable long id, @Valid @RequestBody Attempt attempt, Principal principal) {
        var booking = bookings.findOwnedForPayment(id, principal.getName())
                .orElseThrow(ResourceNotFoundException::new);
        if (booking.getCancelledAt() != null || booking.getAmountPaise() != attempt.expectedAmountPaise()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Check booking status and amount");
        }
        booking.simulatePayment(attempt.scenario() == Scenario.APPROVE);
        return Result.from(booking);
    }
}
