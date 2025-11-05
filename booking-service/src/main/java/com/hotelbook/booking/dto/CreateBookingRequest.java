package com.hotelbook.booking.dto;

import lombok.*;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateBookingRequest {

    private Long roomId;
    private LocalDate startDate;
    private LocalDate endDate;
    private Boolean autoSelect; // true = автоподбор, false = конкретный номер
}
