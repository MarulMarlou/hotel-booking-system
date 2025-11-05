package com.hotelbook.booking.feign;

import com.hotelbook.booking.dto.RoomDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@FeignClient(name = "hotel-service", url = "http://localhost:8082")
public interface HotelServiceClient {

    @GetMapping("/api/rooms")
    ResponseEntity<List<RoomDto>> getAllRooms();

    @GetMapping("/api/rooms/recommend")
    ResponseEntity<List<RoomDto>> getRecommendedRooms(
            @RequestParam("startDate") LocalDate startDate,
            @RequestParam("endDate") LocalDate endDate);

    @GetMapping("/api/rooms/{id}")
    ResponseEntity<RoomDto> getRoomById(@PathVariable("id") Long id);

    @PostMapping("/api/rooms/{id}/confirm-availability")
    ResponseEntity<?> confirmAvailability(
            @PathVariable("id") Long id,
            @RequestBody Map<String, Object> request);

    @PostMapping("/api/rooms/{id}/release")
    ResponseEntity<?> releaseReservation(
            @PathVariable("id") Long id,
            @RequestBody Map<String, Object> request);
}
