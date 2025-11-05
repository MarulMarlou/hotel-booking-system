package com.hotelbook.booking.service;

import com.hotelbook.booking.dto.CreateBookingRequest;
import com.hotelbook.booking.dto.BookingDto;
import com.hotelbook.booking.dto.RoomDto;
import com.hotelbook.booking.entity.Booking;
import com.hotelbook.booking.entity.User;
import com.hotelbook.booking.exception.BookingException;
import com.hotelbook.booking.exception.ResourceNotFoundException;
import com.hotelbook.booking.feign.HotelServiceClient;
import com.hotelbook.booking.repository.BookingRepository;
import com.hotelbook.booking.repository.RequestIdempotencyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepository;
    private final RequestIdempotencyRepository requestIdempotencyRepository;
    private final UserService userService;
    private final HotelServiceClient hotelServiceClient;
    private final IdempotencyService idempotencyService;

    /**
     * Создать бронирование с двухшаговой согласованностью
     * Шаг 1: Создать PENDING бронирование локально
     * Шаг 2: Подтвердить доступность в Hotel Service
     * Если шаг 2 успешен → CONFIRMED, иначе → CANCELLED + компенсация
     */
    @Transactional
    public BookingDto createBooking(Long userId, CreateBookingRequest request) {
        String requestId = UUID.randomUUID().toString();
        log.info("Creating booking for user: {}, roomId: {}, requestId: {}", 
                 userId, request.getRoomId(), requestId);

        // Проверка идемпотентности
        if (idempotencyService.isAlreadyProcessed(requestId)) {
            log.info("Booking request already processed, requestId: {}", requestId);
            return idempotencyService.getStoredResponse(requestId, BookingDto.class);
        }

        User user = userService.getUserById(userId);

        // Шаг 1: Создать PENDING бронирование
        Booking booking = Booking.builder()
            .user(user)
            .roomId(request.getRoomId())
            .startDate(request.getStartDate())
            .endDate(request.getEndDate())
            .status("PENDING")
            .build();

        Booking savedBooking = bookingRepository.save(booking);
        log.info("Booking PENDING created with id: {}", savedBooking.getId());

        try {
            // Шаг 2: Подтвердить доступность в Hotel Service
            Map<String, Object> confirmRequest = new HashMap<>();
            confirmRequest.put("bookingId", savedBooking.getId());
            confirmRequest.put("startDate", request.getStartDate());
            confirmRequest.put("endDate", request.getEndDate());
            confirmRequest.put("requestId", requestId);

            var response = hotelServiceClient.confirmAvailability(request.getRoomId(), confirmRequest);

            if (response.getStatusCode().is2xxSuccessful()) {
                // Успешно - обновить статус на CONFIRMED
                savedBooking.setStatus("CONFIRMED");
                Booking confirmedBooking = bookingRepository.save(savedBooking);
                log.info("Booking CONFIRMED with id: {}", confirmedBooking.getId());

                BookingDto bookingDto = mapToDto(confirmedBooking);
                idempotencyService.storeResponse(requestId, bookingDto);
                return bookingDto;
            } else {
                throw new BookingException("Hotel Service returned error: " + response.getStatusCode());
            }

        } catch (Exception e) {
            log.error("Error during booking confirmation, starting compensation", e);

            // Компенсация: отменить бронирование и освободить номер
            try {
                Map<String, Object> releaseRequest = new HashMap<>();
                releaseRequest.put("bookingId", savedBooking.getId());
                releaseRequest.put("requestId", requestId);

                hotelServiceClient.releaseReservation(request.getRoomId(), releaseRequest);
                log.info("Compensation: Room reservation released for bookingId: {}", savedBooking.getId());
            } catch (Exception ex) {
                log.error("Compensation failed for bookingId: {}", savedBooking.getId(), ex);
            }

            // Отменить бронирование
            savedBooking.setStatus("CANCELLED");
            bookingRepository.save(savedBooking);
            log.info("Booking CANCELLED with id: {}", savedBooking.getId());

            throw new BookingException("Failed to confirm booking: " + e.getMessage());
        }
    }

    public List<BookingDto> getUserBookings(Long userId) {
        log.info("Fetching bookings for user: {}", userId);
        return bookingRepository.findByUserId(userId)
            .stream()
            .map(this::mapToDto)
            .collect(Collectors.toList());
    }

    public BookingDto getBookingById(Long bookingId, Long userId) {
        log.info("Fetching booking: {} for user: {}", bookingId, userId);
        Booking booking = bookingRepository.findByIdAndUserId(bookingId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));
        return mapToDto(booking);
    }

    @Transactional
    public void cancelBooking(Long bookingId, Long userId) {
        log.info("Cancelling booking: {} for user: {}", bookingId, userId);

        Booking booking = bookingRepository.findByIdAndUserId(bookingId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));

        if ("CANCELLED".equals(booking.getStatus())) {
            throw new BookingException("Booking is already cancelled");
        }

        if ("CONFIRMED".equals(booking.getStatus())) {
            // Если это подтверждённое бронирование, отправить release в Hotel Service
            try {
                String requestId = UUID.randomUUID().toString();
                Map<String, Object> releaseRequest = new HashMap<>();
                releaseRequest.put("bookingId", booking.getId());
                releaseRequest.put("requestId", requestId);

                hotelServiceClient.releaseReservation(booking.getRoomId(), releaseRequest);
                log.info("Release request sent to Hotel Service for bookingId: {}", booking.getId());
            } catch (Exception e) {
                log.error("Error releasing room reservation", e);
            }
        }

        booking.setStatus("CANCELLED");
        bookingRepository.save(booking);
        log.info("Booking cancelled with id: {}", bookingId);
    }

    private BookingDto mapToDto(Booking booking) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
        return BookingDto.builder()
            .id(booking.getId())
            .userId(booking.getUser().getId())
            .roomId(booking.getRoomId())
            .startDate(booking.getStartDate())
            .endDate(booking.getEndDate())
            .status(booking.getStatus())
            .createdAt(booking.getCreatedAt().format(formatter))
            .build();
    }
}
