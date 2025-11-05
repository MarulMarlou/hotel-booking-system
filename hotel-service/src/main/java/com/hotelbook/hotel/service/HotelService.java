package com.hotelbook.hotel.service;

import com.hotelbook.hotel.dto.HotelDto;
import com.hotelbook.hotel.dto.RoomDto;
import com.hotelbook.hotel.entity.Hotel;
import com.hotelbook.hotel.entity.Room;
import com.hotelbook.hotel.exception.ResourceNotFoundException;
import com.hotelbook.hotel.repository.HotelRepository;
import com.hotelbook.hotel.repository.RoomRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class HotelService {
    
    private final HotelRepository hotelRepository;
    private final RoomRepository roomRepository;
    private final HotelMapper hotelMapper;

    @Transactional
    public HotelDto createHotel(HotelDto hotelDto) {
        log.info("Creating hotel: {}", hotelDto.getName());
        
        Hotel hotel = Hotel.builder()
            .name(hotelDto.getName())
            .address(hotelDto.getAddress())
            .build();
        
        Hotel savedHotel = hotelRepository.save(hotel);
        log.info("Hotel created with id: {}", savedHotel.getId());
        
        return hotelMapper.toDto(savedHotel);
    }

    public List<HotelDto> getAllHotels() {
        log.info("Fetching all hotels");
        return hotelRepository.findAll()
            .stream()
            .map(hotelMapper::toDto)
            .collect(Collectors.toList());
    }

    public HotelDto getHotelById(Long id) {
        log.info("Fetching hotel with id: {}", id);
        Hotel hotel = hotelRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Hotel not found with id: " + id));
        return hotelMapper.toDto(hotel);
    }

    @Transactional
    public HotelDto updateHotel(Long id, HotelDto hotelDto) {
        log.info("Updating hotel with id: {}", id);
        Hotel hotel = hotelRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Hotel not found with id: " + id));
        hotel.setName(hotelDto.getName());
        hotel.setAddress(hotelDto.getAddress());
        Hotel updatedHotel = hotelRepository.save(hotel);
        log.info("Hotel updated with id: {}", id);
        return hotelMapper.toDto(updatedHotel);
    }

    @Transactional
    public void deleteHotel(Long id) {
        log.info("Deleting hotel with id: {}", id);
        Hotel hotel = hotelRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Hotel not found with id: " + id));
        hotelRepository.delete(hotel);
        log.info("Hotel deleted with id: {}", id);
    }
}
