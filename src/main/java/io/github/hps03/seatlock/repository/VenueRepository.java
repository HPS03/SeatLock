package io.github.hps03.seatlock.repository;

import io.github.hps03.seatlock.domain.Venue;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VenueRepository extends JpaRepository<Venue, Long> {
    List<Venue> findByCityIgnoreCaseOrderByNameAscIdAsc(String city);
}
