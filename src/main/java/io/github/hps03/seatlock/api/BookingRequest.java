package io.github.hps03.seatlock.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// Resolve the customer from authentication and the price from seat inventory.
public record BookingRequest(@NotNull @Positive Long seatId) {}
