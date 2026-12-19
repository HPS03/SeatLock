package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.locking.SeatLock;
import io.github.hps03.seatlock.domain.PriceBreakdown;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.security.Principal;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {
    private final SeatLock lock;
    private final BookingService bookings;

    private final boolean demoPaymentsEnabled;

    public BookingController(SeatLock lock, BookingService bookings,
                             @Value("${seatlock.demo-payments.enabled:false}") boolean demoPaymentsEnabled) {
        this.demoPaymentsEnabled = demoPaymentsEnabled;
        this.lock = lock;
        this.bookings = bookings;
    }

    public record Confirmation(@NotNull @Positive Long seatId,
                               @PositiveOrZero Long expectedTotalPaise) {}

    @GetMapping("/quote")
    public PriceBreakdown quote(@RequestParam long seatId) {
        return bookings.quote(seatId);
    }

    @PostMapping("/confirm")
    public BookingResponse confirm(@Valid @RequestBody Confirmation request, Principal principal) {
        return lock.withLock(request.seatId(),
                () -> bookings.confirm(request.seatId(), principal.getName(), request.expectedTotalPaise()));
    }

    public record History(List<BookingResponse> items, int page, int size, long total, boolean demoPaymentsEnabled) {}

    @GetMapping
    public History history(Principal principal, @RequestParam(defaultValue = "0") int page,
                           @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        }
        var result = bookings.history(principal.getName(), page, size);
        return new History(result.getContent(), page, size, result.getTotalElements(), demoPaymentsEnabled);
    }
}
