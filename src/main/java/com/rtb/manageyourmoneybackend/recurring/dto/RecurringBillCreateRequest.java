package com.rtb.manageyourmoneybackend.recurring.dto;

import com.rtb.manageyourmoneybackend.recurring.enums.AmountType;
import com.rtb.manageyourmoneybackend.recurring.enums.BillKind;
import com.rtb.manageyourmoneybackend.recurring.enums.RecurrenceFrequency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class RecurringBillCreateRequest {

    @NotBlank(message = "Name is required")
    @Size(max = 255, message = "Name must not exceed 255 characters")
    private String name;

    @Size(max = 255, message = "Description must not exceed 255 characters")
    private String description;

    /** Optional; defaults to BILL when null. */
    private BillKind kind;

    /** Optional; defaults to FIXED when null. */
    private AmountType amountType;

    /** Required when amountType is FIXED (or null → FIXED); enforced in the service. */
    @DecimalMin(value = "0.00", message = "Amount must be >= 0")
    private BigDecimal amount;

    @Size(max = 10, message = "Currency must not exceed 10 characters")
    private String currency;

    @NotNull(message = "Category is required")
    private Long categoryId;

    private List<@Size(max = 50) String> paymentMethods;

    @NotNull(message = "Frequency is required")
    private RecurrenceFrequency frequency;

    /** Optional; defaults to 1. */
    @Min(value = 1, message = "Interval must be greater than 0")
    private Integer interval;

    @NotNull(message = "Start date is required")
    private LocalDate startDate;

    /** Optional; must be on/after startDate — enforced in the service. */
    private LocalDate endDate;

    /** Optional; defaults to false. Only allowed for FIXED — enforced in the service. */
    private Boolean autoPost;

    /** Optional; defaults to 3. */
    @Min(value = 0, message = "Reminder days must be between 0 and 30")
    @Max(value = 30, message = "Reminder days must be between 0 and 30")
    private Integer reminderDaysBefore;

    @Size(max = 500, message = "Note must not exceed 500 characters")
    private String note;
}