package com.hotelbook.hotel.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReleaseReservationRequest {
    
    private Long bookingId;
    private String requestId;
}
