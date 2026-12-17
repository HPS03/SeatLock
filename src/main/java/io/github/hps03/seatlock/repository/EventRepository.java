package io.github.hps03.seatlock.repository;

import io.github.hps03.seatlock.domain.Event;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {
    Page<Event> findByStartsAtGreaterThanEqualOrderByStartsAtAscIdAsc(Instant from, Pageable page);
}
