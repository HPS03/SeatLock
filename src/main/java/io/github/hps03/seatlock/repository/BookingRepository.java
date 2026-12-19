package io.github.hps03.seatlock.repository;

import io.github.hps03.seatlock.domain.Booking;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    Optional<Booking> findByIdAndCustomer_Email(Long id, String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id and b.customer.email = :email")
    Optional<Booking> findOwnedForPayment(@Param("id") long id, @Param("email") String email);

    Optional<Booking> findBySeat_IdAndCancelledAtIsNull(Long seatId);

    @EntityGraph(attributePaths = "seat.event.venue")
    Page<Booking> findByCustomer_IdOrderByBookedAtDescIdDesc(Long customerId, Pageable page);
}
