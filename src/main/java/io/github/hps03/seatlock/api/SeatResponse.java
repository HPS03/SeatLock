package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.Seat;

public record SeatResponse(long id, long eventId, String label, long pricePaise) {
    public static SeatResponse from(Seat seat) {
        return new SeatResponse(seat.getId(), seat.getEvent().getId(),
                seat.getLabel(), seat.getPricePaise());
    }
}
