package com.rtb.manageyourmoneybackend.renters.dto;

import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import com.rtb.manageyourmoneybackend.renters.enums.BillPeriodType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RenterPaymentRequest {

    @NotNull(message = "Renter ID is required")
    private Long renterId;

    @NotNull(message = "Amount paid is required")
    private BigDecimal amountPaid;

    @NotNull(message = "Bill period type is required")
    private BillPeriodType billPeriodType;

    @Min(value = 1900, message = "Bill year must be at least 1900")
    @Max(value = 2100, message = "Bill year must not exceed 2100")
    private Integer billYear;

    @Builder.Default
    private String currencySymbol = "₹";

    @Builder.Default
    private BigDecimal houseRent = BigDecimal.ZERO;
    private BigDecimal parkingRent;
    private String note;
    private List<RenterPayment.PaymentExtra> extras;

    // Electricity
    @Builder.Default
    private boolean electricityBillIncluded = false;
    private BigDecimal elecPreviousReading;
    private BigDecimal elecCurrentReading;
    private BigDecimal elecRate;

    // Month Type Fields (Used if billPeriodType == BY_MONTH)
    private Integer fromMonth;
    private Integer fromYear;
    private Integer toYear;
    private Integer toMonth;

    // Date Type Fields (Used if billPeriodType == BY_DATE)
    private Instant fromDate;
    private Instant toDate;
}