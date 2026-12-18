package io.github.hps03.seatlock.events;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.github.hps03.seatlock.api.BookingResponse;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class BookingOutbox {
    private final JdbcTemplate jdbc;
    private final boolean enabled;

    public BookingOutbox(JdbcTemplate jdbc, @Value("${seatlock.kafka.enabled:false}") boolean enabled) {
        this.jdbc = jdbc;
        this.enabled = enabled;
    }

    public record Confirmation(long bookingId, long seatId, long amountPaise,
                               @JsonFormat(shape = JsonFormat.Shape.STRING) Instant bookedAt) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(BookingResponse receipt) {
        if (!enabled) {
            return;
        }
        jdbc.update("""
                INSERT INTO booking_outbox (booking_id, seat_id, amount_paise, booked_at)
                VALUES (?, ?, ?, ?)
                """, receipt.id(), receipt.seatId(), receipt.amountPaise(),
                java.sql.Timestamp.from(receipt.bookedAt()));
    }

    public List<Confirmation> pending() {
        return jdbc.query("""
                SELECT booking_id, seat_id, amount_paise, booked_at
                FROM booking_outbox ORDER BY booking_id LIMIT 50
                """, (row, index) -> new Confirmation(row.getLong("booking_id"), row.getLong("seat_id"),
                row.getLong("amount_paise"), row.getTimestamp("booked_at").toInstant()));
    }

    public void acknowledge(long bookingId) {
        jdbc.update("DELETE FROM booking_outbox WHERE booking_id = ?", bookingId);
    }
}
