package com.rtb.manageyourmoneybackend.renters.dto;

import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import com.rtb.manageyourmoneybackend.renters.enums.BillPeriodType;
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
public class RenterPaymentResponse {
    private Long id;
    private Long renterId;
    private String renterName;
    private String roomNumber;

    private BigDecimal amountPaid;
    private BigDecimal netDemand;
    private BigDecimal houseRent;
    private BigDecimal parkingRent;
    private BigDecimal currentDueOrAdvance;
    private BigDecimal previousDueOrAdvance;

    private String currencySymbol;
    private String note;
    private List<RenterPayment.PaymentExtra> extras;

    private boolean electricityBillIncluded;
    private BigDecimal elecPreviousReading;
    private BigDecimal elecCurrentReading;
    private BigDecimal elecDiffReading;
    private BigDecimal elecRate;
    private BigDecimal elecTotalBill;

    private BillPeriodType billPeriodType;

    // Month Details
    private Integer fromMonth;
    private Integer fromYear;
    private Integer toMonth;
    private Integer toYear;
    private Integer numberOfMonths;

    // Date Details
    private Instant fromDate;
    private Instant toDate;
    private Integer numberOfDays;

    private Instant created;
    private Instant modified;
}