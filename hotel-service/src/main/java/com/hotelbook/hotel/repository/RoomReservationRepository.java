package com.hotelbook.hotel.repository;

import com.hotelbook.hotel.entity.RoomReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface RoomReservationRepository extends JpaRepository<RoomReservation, Long> {

    List<RoomReservation> findByRoomIdAndStatus(Long roomId, String status);

    Optional<RoomReservation> findByBookingIdAndStatus(Long bookingId, String status);

    List<RoomReservation> findByRoomIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
        Long roomId, String status, LocalDate endDate, LocalDate startDate);
}
