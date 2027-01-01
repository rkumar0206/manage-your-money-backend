package com.rtb.manageyourmoneybackend.recurring.dto;

import com.rtb.manageyourmoneybackend.recurring.enums.BillKind;
import com.rtb.manageyourmoneybackend.recurring.enums.OccurrenceStatus;
import com.rtb.manageyourmoneybackend.recurring.enums.PaidSource;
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
public class OccurrenceResponseDTO {

    private Long id;
    private Long billId;
    private String billName;
    private BillKind kind;
    private Long categoryId;
    private String categoryName;
    private List<String> paymentMethods;
    private LocalDate dueDate;
    private BigDecimal expectedAmount;
    private OccurrenceStatus status;
    private Instant paidAt;
    private BigDecimal paidAmount;
    private PaidSource paidSource;
    private Long expenseId;
    private String note;
    private long daysUntilDue;
    private Instant created;
    private Instant modified;
}