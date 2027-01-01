package com.rtb.manageyourmoneybackend.recurring.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ReminderSnoozeRequest {

    @NotNull(message = "Days is required")
    @Min(value = 1, message = "Days must be between 1 and 30")
    @Max(value = 30, message = "Days must be between 1 and 30")
    private Integer days;
}