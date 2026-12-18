package io.github.hps03.seatlock.repository;

import io.github.hps03.seatlock.domain.Event;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {
    @Override
    @EntityGraph(attributePaths = "venue")
    Optional<Event> findById(Long id);

    @EntityGraph(attributePaths = "venue")
    Page<Event> findByStartsAtGreaterThanEqualOrderByStartsAtAscIdAsc(Instant from, Pageable page);
}
