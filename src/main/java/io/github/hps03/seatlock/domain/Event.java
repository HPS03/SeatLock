package io.github.hps03.seatlock.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "events")
public class Event {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    protected Event() {}

    public Event(Venue venue, String title, Instant startsAt) {
        this.venue = venue;
        this.title = title;
        this.startsAt = startsAt;
    }

    public Long getId() { return id; }
    public Venue getVenue() { return venue; }
    public String getTitle() { return title; }
    public Instant getStartsAt() { return startsAt; }
}
