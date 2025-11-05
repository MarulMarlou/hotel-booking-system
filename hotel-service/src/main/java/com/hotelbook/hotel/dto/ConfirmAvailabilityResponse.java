package com.hotelbook.hotel.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfirmAvailabilityResponse {
    
    private Long roomId;
    private Boolean confirmed;
    private String message;
}
