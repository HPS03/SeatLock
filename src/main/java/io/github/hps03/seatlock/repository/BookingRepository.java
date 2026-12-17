package io.github.hps03.seatlock.repository;

import io.github.hps03.seatlock.domain.Booking;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    Optional<Booking> findBySeat_IdAndCancelledAtIsNull(Long seatId);

    Page<Booking> findByCustomer_IdOrderByBookedAtDescIdDesc(Long customerId, Pageable page);
}
