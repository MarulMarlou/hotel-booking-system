package com.hotelbook.hotel.dto;

import lombok.*;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfirmAvailabilityRequest {
    
    private Long bookingId;
    private LocalDate startDate;
    private LocalDate endDate;
    private String requestId;
}
