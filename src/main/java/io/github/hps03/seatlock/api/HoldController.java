package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.locking.SeatLock;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HoldController {
    private final SeatLock lock;
    private final HoldService holds;

    public HoldController(SeatLock lock, HoldService holds) {
        this.lock = lock;
        this.holds = holds;
    }

    @PostMapping("/api/holds")
    public HoldService.Hold hold(@Valid @RequestBody BookingRequest input, Principal customer) {
        // The proxied service commits before withLock releases the Redis lease.
        return lock.withLock(input.seatId(), () -> holds.reserve(input.seatId(), customer.getName()));
    }
}
