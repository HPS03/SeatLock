package io.github.hps03.seatlock.domain;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Entity
@Table(name = "seats", uniqueConstraints = @UniqueConstraint(columnNames = {"event_id", "label"}))
public class Seat {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(name = "label", nullable = false, length = 32)
    private String label;

    @Column(name = "price_paise", nullable = false)
    private long pricePaise;

    @Column(name = "hold_owner_id")
    private Long holdOwnerId;

    @Column(name = "hold_until")
    private Instant holdUntil;

    // Repeating the same request cannot extend an active hold.
    public Optional<Instant> tryHold(long customerId, Instant now) {
        Instant start = event.getStartsAt();
        if (!now.isBefore(start)) {
            return Optional.empty();
        }
        if (holdUntil != null && now.isBefore(holdUntil)) {
            return holdOwnerId.equals(customerId) ? Optional.of(holdUntil) : Optional.empty();
        }
        Instant deadline = now.plus(Duration.ofMinutes(5));
        holdUntil = deadline.isBefore(start) ? deadline : start;
        holdOwnerId = customerId;
        return Optional.of(holdUntil);
    }

    public boolean consumeHold(long customerId, Instant now) {
        if (holdOwnerId == null || !holdOwnerId.equals(customerId) || holdUntil == null
                || !now.isBefore(holdUntil) || !now.isBefore(event.getStartsAt())) {
            return false;
        }
        holdOwnerId = null;
        holdUntil = null;
        return true;
    }

    protected Seat() {}

    public Seat(Event event, String label, long pricePaise) {
        this.event = event;
        this.label = label;
        if (pricePaise < 0) {
            throw new IllegalArgumentException("Amount cannot be negative");
        }
        this.pricePaise = pricePaise;
    }

    public Long getId() { return id; }
    public Event getEvent() { return event; }
    public String getLabel() { return label; }
    public long getPricePaise() { return pricePaise; }
}
