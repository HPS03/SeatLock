package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.Booking;
import io.github.hps03.seatlock.domain.PriceBreakdown;
import java.time.Instant;

public record BookingResponse(long id, long seatId, long amountPaise,
                              Instant bookedAt, Instant cancelledAt, PriceBreakdown price,
                              Booking.PaymentStatus paymentStatus) {
    public static BookingResponse from(Booking booking) {
        return new BookingResponse(booking.getId(), booking.getSeat().getId(),
                booking.getAmountPaise(), booking.getBookedAt(), booking.getCancelledAt(), booking.getPrice(),
                booking.getPaymentStatus());
    }
}
