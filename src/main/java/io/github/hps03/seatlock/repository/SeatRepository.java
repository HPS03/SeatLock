package io.github.hps03.seatlock.repository;

import io.github.hps03.seatlock.domain.Seat;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SeatRepository extends JpaRepository<Seat, Long> {
    List<Seat> findByEvent_IdOrderByLabelAsc(Long eventId);

    Optional<Seat> findByEvent_IdAndLabel(Long eventId, String label);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Seat s where s.id = :id")
    Optional<Seat> findForUpdate(@Param("id") long id);

    interface SeatAvailability {
        long getId();
        String getLabel();
        long getPricePaise();
        boolean getAvailable();
    }

    @Query(value = """
            SELECT s.id AS "id", s.label AS "label", s.price_paise AS "pricePaise",
                   CASE WHEN e.starts_at > :now
                       AND (s.hold_until IS NULL OR s.hold_until <= :now)
                       AND NOT EXISTS (
                       SELECT 1 FROM bookings b
                       WHERE b.seat_id = s.id AND b.cancelled_at IS NULL
                   ) THEN TRUE ELSE FALSE END AS "available"
            FROM seats s JOIN events e ON e.id = s.event_id
            WHERE s.event_id = :eventId
            ORDER BY s.label
            """, nativeQuery = true)
    List<SeatAvailability> availability(@Param("eventId") long eventId,
                                        @Param("now") java.time.Instant now);
}
