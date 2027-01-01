package com.rtb.manageyourmoneybackend.recurring.dto;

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
public class NextDueDTO {

    private Long occurrenceId;
    private Long billId;
    private String billName;
    private LocalDate dueDate;
    private BigDecimal expectedAmount;
    private long daysUntilDue;
}