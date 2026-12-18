package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.Seat;
import io.github.hps03.seatlock.repository.EventRepository;
import io.github.hps03.seatlock.repository.SeatRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class SeatController {
    private final EventRepository events;
    private final SeatRepository seats;

    public SeatController(EventRepository events, SeatRepository seats) {
        this.events = events;
        this.seats = seats;
    }

    public record CreateSeat(@NotBlank @Size(max = 32) String label,
                             @NotNull @PositiveOrZero Long pricePaise) {}

    @GetMapping("/events/{eventId}/seats")
    public List<SeatRepository.SeatAvailability> list(@PathVariable long eventId) {
        if (!events.existsById(eventId)) {
            throw new ResourceNotFoundException();
        }
        return seats.availability(eventId, Instant.now());
    }

    @PostMapping("/admin/events/{eventId}/seats")
    public ResponseEntity<?> create(@PathVariable long eventId, @Valid @RequestBody CreateSeat input) {
        var event = events.findById(eventId).orElseThrow(ResourceNotFoundException::new);
        if (!event.getStartsAt().isAfter(Instant.now())) {
            return conflict("The event has already started.");
        }
        String label = input.label().strip();
        try {
            var seat = seats.saveAndFlush(new Seat(event, label, input.pricePaise()));
            return ResponseEntity.status(HttpStatus.CREATED).body(SeatResponse.from(seat));
        } catch (DataIntegrityViolationException ex) {
            // The unique constraint also covers simultaneous requests for the same label.
            if (seats.findByEvent_IdAndLabel(eventId, label).isPresent()) {
                return conflict("This seat label already exists for the event.");
            }
            throw ex;
        }
    }

    private ResponseEntity<ProblemDetail> conflict(String message) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, message));
    }
}
