package com.rtb.manageyourmoneybackend.recurring.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class SkipOccurrenceRequest {

    @Size(max = 500, message = "Note must not exceed 500 characters")
    private String note;
}