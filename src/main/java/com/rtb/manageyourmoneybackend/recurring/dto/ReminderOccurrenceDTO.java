package com.rtb.manageyourmoneybackend.recurring.dto;

import com.rtb.manageyourmoneybackend.recurring.enums.OccurrenceStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReminderOccurrenceDTO {

    private Long id;
    private Long billId;
    private String billName;
    private LocalDate dueDate;
    private BigDecimal expectedAmount;
    private OccurrenceStatus status;
}