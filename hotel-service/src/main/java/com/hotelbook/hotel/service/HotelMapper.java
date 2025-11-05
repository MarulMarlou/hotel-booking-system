package com.hotelbook.hotel.service;

import com.hotelbook.hotel.dto.HotelDto;
import com.hotelbook.hotel.dto.RoomDto;
import com.hotelbook.hotel.entity.Hotel;
import com.hotelbook.hotel.entity.Room;
import org.springframework.stereotype.Component;

@Component
public class HotelMapper {
    
    public HotelDto toDto(Hotel hotel) {
        if (hotel == null) {
            return null;
        }
        return HotelDto.builder()
            .id(hotel.getId())
            .name(hotel.getName())
            .address(hotel.getAddress())
            .build();
    }

    public Hotel toEntity(HotelDto hotelDto) {
        if (hotelDto == null) {
            return null;
        }
        return Hotel.builder()
            .id(hotelDto.getId())
            .name(hotelDto.getName())
            .address(hotelDto.getAddress())
            .build();
    }

    public Room dtoToRoom(RoomDto roomDto) {
        if (roomDto == null) {
            return null;
        }
        return Room.builder()
            .id(roomDto.getId())
            .number(roomDto.getNumber())
            .available(true)  // ← добавляем
            .build();
    }

    public RoomDto roomToDto(Room room) {
        if (room == null) {
            return null;
        }
        return RoomDto.builder()
            .id(room.getId())
            .hotelId(room.getHotel() != null ? room.getHotel().getId() : null)
            .number(room.getNumber())
            .available(room.getAvailable())  // ← добавляем
            .build();
    }
}
