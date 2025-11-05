package com.hotelbook.booking.repository;

import com.hotelbook.booking.entity.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByUserId(Long userId);

    List<Booking> findByUserIdAndStatus(Long userId, String status);

    List<Booking> findByRoomIdAndStatus(Long roomId, String status);

    List<Booking> findByRoomIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
        Long roomId, String status, LocalDate endDate, LocalDate startDate);

    Optional<Booking> findByIdAndUserId(Long bookingId, Long userId);
}
