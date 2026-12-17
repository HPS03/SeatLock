package io.github.hps03.seatlock.domain;

import jakarta.persistence.*;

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
