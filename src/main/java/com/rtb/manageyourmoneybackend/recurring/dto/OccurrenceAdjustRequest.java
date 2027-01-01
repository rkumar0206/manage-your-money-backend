package com.rtb.manageyourmoneybackend.recurring.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
public class OccurrenceAdjustRequest {

    /** Optional; moves this occurrence to a new due date. Rejects collisions with other occurrences of the same bill. */
    private LocalDate dueDate;

    /** Optional; overrides expected amount for this occurrence only. */
    @DecimalMin(value = "0.00", message = "Expected amount must be >= 0")
    private BigDecimal expectedAmount;

    @Size(max = 500, message = "Note must not exceed 500 characters")
    private String note;
}