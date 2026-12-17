package io.github.hps03.seatlock.repository;

import io.github.hps03.seatlock.domain.Seat;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SeatRepository extends JpaRepository<Seat, Long> {
    List<Seat> findByEvent_IdOrderByLabelAsc(Long eventId);

    Optional<Seat> findByEvent_IdAndLabel(Long eventId, String label);
}
