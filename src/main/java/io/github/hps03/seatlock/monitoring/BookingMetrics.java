package io.github.hps03.seatlock.monitoring;

import io.github.hps03.seatlock.api.BookingResponse;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class BookingMetrics {
    private final Counter confirmations;

    public BookingMetrics(MeterRegistry registry) {
        confirmations = Counter.builder("seatlock.bookings.confirmed")
                .description("New bookings committed by this application instance")
                .register(registry);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void confirmed(BookingResponse receipt) {
        confirmations.increment();
    }
}
