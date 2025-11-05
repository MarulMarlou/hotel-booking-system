package com.hotelbook.hotel.controller;

import com.hotelbook.hotel.dto.*;
import com.hotelbook.hotel.service.RoomService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Comparator;


@Slf4j
@RestController
@RequestMapping("/api/rooms")
@RequiredArgsConstructor
public class RoomController {

    private final RoomService roomService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RoomDto> createRoom(@RequestBody RoomDto roomDto) {
        log.info("POST /api/rooms - Creating room: {}", roomDto.getNumber());
        RoomDto createdRoom = roomService.createRoom(roomDto);
        return ResponseEntity.status(HttpStatus.CREATED).body(createdRoom);
    }

    @GetMapping
    @PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
    public ResponseEntity<List<RoomDto>> getAllRooms() {
        log.info("GET /api/rooms - Fetching all rooms");
        List<RoomDto> rooms = roomService.getAllRooms();
        return ResponseEntity.ok(rooms);
    }

    @GetMapping("/recommend")
    @PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
    public ResponseEntity<List<RoomDto>> getRecommendedRooms(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        log.info("GET /api/rooms/recommend - Fetching recommended rooms for {} to {}", startDate, endDate);
        List<RoomDto> rooms = roomService.getAvailableRooms(startDate, endDate)
            .stream()
            .sorted(Comparator.comparingInt((RoomDto r) -> r.getTimesBooked())
                .thenComparingLong(RoomDto::getId))
            .collect(Collectors.toList());
        return ResponseEntity.ok(rooms);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
    public ResponseEntity<RoomDto> getRoomById(@PathVariable Long id) {
        log.info("GET /api/rooms/{} - Fetching room", id);
        RoomDto room = roomService.getRoomById(id);
        return ResponseEntity.ok(room);
    }

    @PostMapping("/{id}/confirm-availability")
    public ResponseEntity<ConfirmAvailabilityResponse> confirmAvailability(
            @PathVariable Long id,
            @RequestBody ConfirmAvailabilityRequest request) {
        log.info("POST /api/rooms/{}/confirm-availability - bookingId: {}, requestId: {}", 
                 id, request.getBookingId(), request.getRequestId());
        ConfirmAvailabilityResponse response = roomService.confirmAvailability(id, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/release")
    public ResponseEntity<Void> releaseReservation(
            @PathVariable Long id,
            @RequestBody ReleaseReservationRequest request) {
        log.info("POST /api/rooms/{}/release - bookingId: {}, requestId: {}", 
                 id, request.getBookingId(), request.getRequestId());
        roomService.releaseReservation(id, request);
        return ResponseEntity.ok().build();
    }
}
