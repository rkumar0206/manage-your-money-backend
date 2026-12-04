package com.rtb.manageyourmoneybackend.renters.dto;

import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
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
public class RenterPaymentPrefillResponse {
    private BigDecimal previousDueOrAdvance;
    private BigDecimal houseRent;
    private BigDecimal parkingRent;

    private List<RenterPayment.PaymentExtra> extras;

    private boolean electricityBillIncluded;
    private BigDecimal elecPreviousReading;
    private BigDecimal elecRate;

    // Suggested Next Dates (Pre-filled)
    private Integer nextFromMonth;
    private Integer nextFromYear;
    private Integer nextToMonth;
    private Integer nextToYear;

    private Instant nextFromDate;
    private Instant nextToDate;
}