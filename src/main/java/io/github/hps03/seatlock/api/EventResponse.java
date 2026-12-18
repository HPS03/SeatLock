package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.Event;
import java.time.Instant;

public record EventResponse(long id, String title, Instant startsAt,
                            long venueId, String venueName, String city) {
    public static EventResponse from(Event event) {
        var venue = event.getVenue();
        return new EventResponse(event.getId(), event.getTitle(), event.getStartsAt(),
                venue.getId(), venue.getName(), venue.getCity());
    }
}
