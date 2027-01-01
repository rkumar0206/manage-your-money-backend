package com.rtb.manageyourmoneybackend.recurring.dto;

import com.rtb.manageyourmoneybackend.recurring.enums.AmountType;
import com.rtb.manageyourmoneybackend.recurring.enums.BillKind;
import com.rtb.manageyourmoneybackend.recurring.enums.BillStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.RecurrenceFrequency;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecurringBillResponseDTO {

    private Long id;
    private String name;
    private String description;
    private BillKind kind;
    private AmountType amountType;
    private BigDecimal amount;
    private String currency;
    private Long categoryId;
    private String categoryName;
    private List<String> paymentMethods;
    private RecurrenceFrequency frequency;
    private int interval;
    private LocalDate startDate;
    private LocalDate endDate;
    private LocalDate nextDueDate;
    private BillStatus status;
    private boolean autoPost;
    private int reminderDaysBefore;
    private String note;
    private BigDecimal monthlyEquivalent;
    private BigDecimal yearlyEquivalent;
    private Instant created;
    private Instant modified;
    private boolean synced;
}