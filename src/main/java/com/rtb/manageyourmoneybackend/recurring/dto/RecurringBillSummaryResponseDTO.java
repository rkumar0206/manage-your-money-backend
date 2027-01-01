package com.rtb.manageyourmoneybackend.recurring.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecurringBillSummaryResponseDTO {

    private long activeCount;
    private long pausedCount;
    private long overdueCount;
    private long dueThisWeekCount;
    private BigDecimal monthlyTotal;
    private BigDecimal yearlyTotal;
    private BigDecimal subscriptionMonthlyTotal;
    private List<CategoryMonthlyAmountDTO> byCategory;
    private NextDueDTO nextDue;
}