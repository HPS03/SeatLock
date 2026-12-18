package io.github.hps03.seatlock.api;

import io.github.hps03.seatlock.domain.PriceBreakdown;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PricingService {
    private final long feePaise;

    public PricingService(@Value("${seatlock.booking.fee-paise:0}") long feePaise) {
        if (feePaise < 0) {
            throw new IllegalArgumentException("Booking fee cannot be negative");
        }
        this.feePaise = feePaise;
    }

    public PriceBreakdown quote(long basePaise) {
        long fee = basePaise == 0 ? 0 : feePaise;
        try {
            return new PriceBreakdown(basePaise, fee, Math.addExact(basePaise, fee));
        } catch (ArithmeticException overflow) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Price exceeds supported range");
        }
    }
}
