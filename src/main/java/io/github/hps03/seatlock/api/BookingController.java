package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.locking.SeatLock;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {
    private final SeatLock lock;
    private final BookingService bookings;

    public BookingController(SeatLock lock, BookingService bookings) {
        this.lock = lock;
        this.bookings = bookings;
    }

    @PostMapping("/confirm")
    public BookingResponse confirm(@Valid @RequestBody BookingRequest request, Principal principal) {
        return lock.withLock(request.seatId(),
                () -> bookings.confirm(request.seatId(), principal.getName()));
    }

    public record History(List<BookingResponse> items, int page, int size, long total) {}

    @GetMapping
    public History history(Principal principal, @RequestParam(defaultValue = "0") int page,
                           @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        }
        var result = bookings.history(principal.getName(), page, size);
        return new History(result.getContent(), page, size, result.getTotalElements());
    }
}
