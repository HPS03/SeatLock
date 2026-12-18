package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.Event;
import io.github.hps03.seatlock.repository.EventRepository;
import io.github.hps03.seatlock.repository.VenueRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class EventController {
    private final EventRepository events;
    private final VenueRepository venues;

    private final EventCache cache;

    public EventController(EventRepository events, VenueRepository venues, EventCache cache) {
        this.cache = cache;
        this.events = events;
        this.venues = venues;
    }

    public record CreateEvent(@NotNull @Positive Long venueId,
                              @NotBlank @Size(max = 200) String title,
                              @NotNull @Future Instant startsAt) {}

    public record EventPage(List<EventResponse> items, int page, int size, long total) {}

    @GetMapping("/events")
    @Transactional(readOnly = true)
    public EventPage upcoming(@RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        }
        var results = events.findByStartsAtGreaterThanEqualOrderByStartsAtAscIdAsc(
                Instant.now(), PageRequest.of(page, size));
        return new EventPage(results.map(EventResponse::from).getContent(), page, size,
                results.getTotalElements());
    }

    @GetMapping("/events/{id}")
    public EventResponse details(@PathVariable long id) {
        return cache.get(id, () -> events.findById(id).map(EventResponse::from)
                .orElseThrow(ResourceNotFoundException::new));
    }

    @PostMapping("/admin/events")
    @Transactional
    public ResponseEntity<EventResponse> create(@Valid @RequestBody CreateEvent input) {
        var venue = venues.findById(input.venueId()).orElseThrow(ResourceNotFoundException::new);
        var event = events.save(new Event(venue, input.title().strip(), input.startsAt()));
        return ResponseEntity.created(URI.create("/api/events/" + event.getId()))
                .body(EventResponse.from(event));
    }
}
