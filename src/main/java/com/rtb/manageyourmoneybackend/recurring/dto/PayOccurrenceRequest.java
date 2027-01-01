package com.rtb.manageyourmoneybackend.recurring.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class PayOccurrenceRequest {

    /** Required when the occurrence has no expected amount (variable bills); optional override otherwise. */
    @DecimalMin(value = "0.00", message = "Amount must be >= 0")
    private BigDecimal amount;

    /** Defaults to now when null. Also used as the linked expense's created timestamp. */
    private Instant paidAt;

    /** Optional override; defaults to the bill's payment methods. */
    private List<@Size(max = 50) String> paymentMethods;

    /** Optional override; defaults to the bill's name. */
    private String spentOn;

    @Size(max = 500, message = "Note must not exceed 500 characters")
    private String note;
}