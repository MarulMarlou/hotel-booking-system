package com.hotelbook.hotel.service;

import com.hotelbook.hotel.dto.*;
import com.hotelbook.hotel.entity.Room;
import com.hotelbook.hotel.entity.Hotel;
import com.hotelbook.hotel.entity.RoomReservation;
import com.hotelbook.hotel.exception.ResourceNotFoundException;
import com.hotelbook.hotel.exception.RoomNotAvailableException;
import com.hotelbook.hotel.repository.RoomRepository;
import com.hotelbook.hotel.repository.HotelRepository;
import com.hotelbook.hotel.repository.RoomReservationRepository;

import jakarta.annotation.PostConstruct;

import com.hotelbook.hotel.repository.RequestIdempotencyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.stream.Collectors;
import java.util.Optional;
import java.time.LocalDate;

@Slf4j
@Service
@RequiredArgsConstructor
public class RoomService {
    
    private final RoomRepository roomRepository;
    private final HotelRepository hotelRepository;
    private final RoomReservationRepository roomReservationRepository;
    private final RequestIdempotencyRepository requestIdempotencyRepository;
    private final HotelMapper hotelMapper;
    private final IdempotencyService idempotencyService;

    @Transactional
    public RoomDto createRoom(RoomDto roomDto) {
        log.info("Creating room: {} in hotel: {}", roomDto.getNumber(), roomDto.getHotelId());
        
        // Получаем отель
        Hotel hotel = hotelRepository.findById(roomDto.getHotelId())
            .orElseThrow(() -> new ResourceNotFoundException("Hotel not found with id: " + roomDto.getHotelId()));
        
        // Создаём номер
        Room room = Room.builder()
            .number(roomDto.getNumber())
            .hotel(hotel)
            .available(true)
            .timesBooked(0)
            .build();
        
        Room savedRoom = roomRepository.save(room);
        log.info("Room created with id: {}", savedRoom.getId());
        return hotelMapper.roomToDto(savedRoom);
    }

    public List<RoomDto> getAvailableRooms(LocalDate startDate, LocalDate endDate) {
        log.info("Fetching available rooms for dates: {} to {}", startDate, endDate);
        return roomRepository.findAvailableRooms(startDate, endDate)
            .stream()
            .map(hotelMapper::roomToDto)
            .collect(Collectors.toList());
    }

    public List<RoomDto> getAllRooms() {
        log.info("Fetching all rooms");
        return roomRepository.findAll()
            .stream()
            .map(hotelMapper::roomToDto)
            .collect(Collectors.toList());
    }

    public RoomDto getRoomById(Long id) {
        log.info("Fetching room with id: {}", id);
        Room room = roomRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Room not found with id: " + id));
        return hotelMapper.roomToDto(room);
    }

    // Подтвердить доступность номера и создать временную блокировку
    @Transactional
    public ConfirmAvailabilityResponse confirmAvailability(Long roomId, ConfirmAvailabilityRequest request) {
        String requestId = request.getRequestId();

        // идемпотентность
        if (idempotencyService.isAlreadyProcessed(requestId)) {
            log.info("Request already processed, requestId: {}", requestId);
            return idempotencyService.getStoredResponse(requestId, ConfirmAvailabilityResponse.class);
        }

        log.info("Confirming availability for room: {}, bookingId: {}, requestId: {}", roomId, request.getBookingId(), requestId);
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new ResourceNotFoundException("Room not found with id: " + roomId));
        if (!room.getAvailable()) {
            throw new RoomNotAvailableException("Room is not operational: " + roomId);
        }

        // Пересечения с существующими резервированиями
        List<RoomReservation> conflicts = roomReservationRepository.findByRoomIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(roomId, "RESERVED", request.getEndDate(), request.getStartDate());
        if (!conflicts.isEmpty()) {
            log.warn("Room {} has conflicts for dates {} to {}", roomId, request.getStartDate(), request.getEndDate());
            throw new RoomNotAvailableException("Room is not available for requested dates");
        }

        //временная резервация 
        RoomReservation reservation = RoomReservation.builder()
            .room(room)
            .bookingId(request.getBookingId())
            .startDate(request.getStartDate())
            .endDate(request.getEndDate())
            .status("RESERVED")
            .build();
        RoomReservation savedReservation = roomReservationRepository.save(reservation);
        log.info("Room reservation created with id: {}, rromId: {}", savedReservation.getId(), roomId);
        ConfirmAvailabilityResponse response = ConfirmAvailabilityResponse.builder()
            .roomId(roomId)
            .confirmed(true)
            .message("Room is available and reserved")
            .build();

        //сохраняем результат для идемпотентности
        idempotencyService.storeResponse(requestId, response);

        return response;
    }

    // отмена временной блокировки
    @Transactional
    public void releaseReservation(Long roomId, ReleaseReservationRequest request) {
        String requestId = request.getRequestId();

        //идемпотентность
        if (idempotencyService.isAlreadyProcessed(requestId)) {
            log.info("Release request already processed, requestId: {}", requestId);
            return;
        }
        log.info("Releasing reservation for room: {}, bookingId: {}, requestId: {}", roomId, request.getBookingId(), requestId);
        
        Optional<RoomReservation> reservation = roomReservationRepository.findByBookingIdAndStatus(request.getBookingId(), "RESERVED");
        if (reservation.isPresent()) {
            RoomReservation res = reservation.get();
            res.setStatus("RELEASED");
            roomReservationRepository.save(res);
            log.info("Room reservation released, reservationId: {}", res.getId());
        } else {
            log.warn("No active reservation found for bookingId: {}", request.getBookingId());
        }

        // сохраняем
        idempotencyService.storeResponse(requestId, "OK");
    }

    @Transactional
    public void incrementTimesBooked(Long roomId) {
        log.info("Incrementing times_booked for room: {}", roomId);
        Room room = roomRepository.findById(roomId)
            .orElseThrow(() -> new ResourceNotFoundException("Room not found with id: " + roomId));
        room.setTimesBooked(room.getTimesBooked() + 1);
        roomRepository.save(room);
    }

    @Transactional
    @PostConstruct
    public void initializeData() {
        log.info("Initializing test data...");
        
        // Создаём Hotel с ID=1
        if (hotelRepository.findById(1L).isEmpty()) {
            Hotel hotel = Hotel.builder()
                .name("Test Hotel")
                .address("123 Main St")
                .build();
            hotelRepository.save(hotel);
            log.info("✅ Hotel initialized");
        }
    }
}
