package com.hotelbook.booking.controller;

import com.hotelbook.booking.dto.BookingDto;
import com.hotelbook.booking.dto.CreateBookingRequest;
import com.hotelbook.booking.security.JwtAuthenticationToken;
import com.hotelbook.booking.service.BookingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/booking")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    @PostMapping
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<BookingDto> createBooking(
            Authentication authentication,
            @RequestBody CreateBookingRequest request) {
        
        JwtAuthenticationToken jwtAuth = (JwtAuthenticationToken) authentication;
        Long userId = jwtAuth.getUserId();
        
        log.info("POST /api/booking - Creating booking for user: {}", userId);
        BookingDto booking = bookingService.createBooking(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(booking);
    }

    @GetMapping("s")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<BookingDto>> getUserBookings(Authentication authentication) {
        JwtAuthenticationToken jwtAuth = (JwtAuthenticationToken) authentication;
        Long userId = jwtAuth.getUserId();
        
        log.info("GET /api/bookings - Fetching bookings for user: {}", userId);
        List<BookingDto> bookings = bookingService.getUserBookings(userId);
        return ResponseEntity.ok(bookings);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<BookingDto> getBookingById(
            Authentication authentication,
            @PathVariable Long id) {
        
        JwtAuthenticationToken jwtAuth = (JwtAuthenticationToken) authentication;
        Long userId = jwtAuth.getUserId();
        
        log.info("GET /api/booking/{} - Fetching booking for user: {}", id, userId);
        BookingDto booking = bookingService.getBookingById(id, userId);
        return ResponseEntity.ok(booking);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<Void> cancelBooking(
            Authentication authentication,
            @PathVariable Long id) {
        
        JwtAuthenticationToken jwtAuth = (JwtAuthenticationToken) authentication;
        Long userId = jwtAuth.getUserId();
        
        log.info("DELETE /api/booking/{} - Cancelling booking for user: {}", id, userId);
        bookingService.cancelBooking(id, userId);
        return ResponseEntity.noContent().build();
    }
}
