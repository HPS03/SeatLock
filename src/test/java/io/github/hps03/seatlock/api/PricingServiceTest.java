package io.github.hps03.seatlock.api;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class PricingServiceTest {
    @Test
    void feeRequiresAnExplicitMatchingTotal() {
        var price = new PricingService(50).quote(100);
        assertFalse(price.accepts(null));
        assertFalse(price.accepts(100L));
        assertTrue(price.accepts(150L));
    }

    @Test
    void freeSeatsAndZeroFeeKeepExistingBehaviour() {
        assertEquals(0, new PricingService(50).quote(0).totalPaise());
        assertTrue(new PricingService(0).quote(500).accepts(null));
    }

    @Test
    void rejectsNegativeFeeAndOverflow() {
        assertThrows(IllegalArgumentException.class, () -> new PricingService(-1));
        assertThrows(ResponseStatusException.class, () -> new PricingService(1).quote(Long.MAX_VALUE));
    }
}
