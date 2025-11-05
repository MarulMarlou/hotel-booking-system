package com.hotelbook.hotel.repository;

import com.hotelbook.hotel.entity.Room;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface RoomRepository extends JpaRepository<Room, Long> {

    List<Room> findByHotelIdAndAvailableTrue(Long hotelId);

    Optional<Room> findByIdAndAvailableTrue(Long roomId);

    @Query("""
            SELECT r FROM Room r
            WHERE r.available = true
            AND r.id NOT IN (
                SELECT rr.room.id FROM RoomReservation rr
                WHERE rr.status = 'RESERVED'
                AND (
                    (rr.startDate <= :endDate AND rr.endDate >= :startDate)
                )
            )
            ORDER BY r.timesBooked ASC, r.id ASC
            """)
    List<Room> findAvailableRooms(@Param("startDate") LocalDate startDate,
                                    @Param("endDate") LocalDate endDate);
}