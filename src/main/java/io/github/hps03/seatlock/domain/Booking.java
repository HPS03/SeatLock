package io.github.hps03.seatlock.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "bookings")
public class Booking {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private AppUser customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seat_id", nullable = false)
    private Seat seat;

    @Column(name = "booked_at", nullable = false)
    private Instant bookedAt;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(name = "fee_paise", nullable = false)
    private long feePaise;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    public enum PaymentStatus { UNPAID, NOT_REQUIRED, DEMO_DECLINED, DEMO_APPROVED }

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 24)
    private PaymentStatus paymentStatus;

    @Version
    private long version;

    protected Booking() {}

    public Booking(AppUser customer, Seat seat, Instant bookedAt, long amountPaise) {
        this(customer, seat, bookedAt, new PriceBreakdown(amountPaise, 0, amountPaise));
    }

    public Booking(AppUser customer, Seat seat, Instant bookedAt, PriceBreakdown price) {
        this.customer = customer;
        this.seat = seat;
        this.bookedAt = bookedAt;
        this.amountPaise = price.totalPaise();
        this.feePaise = price.feePaise();
        paymentStatus = amountPaise == 0 ? PaymentStatus.NOT_REQUIRED : PaymentStatus.UNPAID;
    }

    public PriceBreakdown getPrice() {
        return new PriceBreakdown(amountPaise - feePaise, feePaise, amountPaise);
    }

    public Long getId() { return id; }
    public AppUser getCustomer() { return customer; }
    public Seat getSeat() { return seat; }
    public Instant getBookedAt() { return bookedAt; }
    public long getAmountPaise() { return amountPaise; }
    public Instant getCancelledAt() { return cancelledAt; }

    public PaymentStatus getPaymentStatus() { return paymentStatus; }

    public PaymentStatus simulatePayment(boolean approve) {
        if (cancelledAt != null) {
            throw new IllegalStateException("Cancelled booking");
        }
        if (paymentStatus == PaymentStatus.UNPAID || paymentStatus == PaymentStatus.DEMO_DECLINED) {
            paymentStatus = approve ? PaymentStatus.DEMO_APPROVED : PaymentStatus.DEMO_DECLINED;
        }
        return paymentStatus;
    }

    public void cancel(Instant when) {
        if (cancelledAt != null || when.isBefore(bookedAt)) {
            throw new IllegalStateException("Invalid cancellation");
        }
        cancelledAt = when;
    }
}
