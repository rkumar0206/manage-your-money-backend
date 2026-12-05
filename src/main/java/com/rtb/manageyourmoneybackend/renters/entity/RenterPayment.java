package com.rtb.manageyourmoneybackend.renters.entity;

import com.rtb.manageyourmoneybackend.renters.enums.BillPeriodType;
import com.rtb.manageyourmoneybackend.user.model.UserEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "renter_payments")
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class RenterPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "renter_id", nullable = false)
    private Renter renter;

    @Column(name = "firestore_key", nullable = false, unique = true)
    private String firestoreKey;

    @Column(name = "house_rent", nullable = false)
    @Builder.Default
    private BigDecimal houseRent = BigDecimal.ZERO;

    @Column(name = "parking_rent")
    @Builder.Default
    private BigDecimal parkingRent = BigDecimal.ZERO;

    @Column(name = "net_demand", nullable = false)
    @Builder.Default
    private BigDecimal netDemand = BigDecimal.ZERO;

    @Column(name = "amount_paid", nullable = false)
    private BigDecimal amountPaid;

    // Extras Array mapped to JSONB
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private List<PaymentExtra> extras;

    // Electricity Bill Info
    @Column(name = "electricity_bill_included")
    @Builder.Default
    private boolean electricityBillIncluded = false;
    @Column(name = "elec_current_reading")
    private BigDecimal elecCurrentReading;
    @Column(name = "elec_previous_reading")
    private BigDecimal elecPreviousReading;
    @Column(name = "elec_diff_reading")
    private BigDecimal elecDiffReading;
    @Column(name = "elec_rate")
    private BigDecimal elecRate;
    @Column(name = "elec_total_bill")
    private BigDecimal elecTotalBill;

    // Bill Period Info
    @Enumerated(EnumType.STRING)
    @Column(name = "bill_period_type")
    private BillPeriodType billPeriodType;
    @Column(name = "bill_year")
    private Integer billYear;

    // Month Type
    @Column(name = "from_month")
    private Integer fromMonth;
    @Column(name = "from_year")
    private Integer fromYear;
    @Column(name = "to_month")
    private Integer toMonth;
    @Column(name = "to_year")
    private Integer toYear;
    @Column(name = "number_of_months")
    private Integer numberOfMonths;

    // Date Type (using Long to match Android epoch ms)
    @Column(name = "fromDate")
    private Instant fromDate;
    @Column(name = "toDate")
    private Instant toDate;
    @Column(name = "numberOfDays")
    private Integer numberOfDays;

    @Column(name = "previous_due_or_advance", nullable = false)
    @Builder.Default
    private BigDecimal previousDueOrAdvance = BigDecimal.ZERO;

    @Column(name = "currency_symbol")
    @Builder.Default
    private String currencySymbol = "₹";

    @Column(columnDefinition = "TEXT")
    private String note;

    @Column(name = "synced")
    @Builder.Default
    private boolean synced = true;


    @Column(nullable = false, updatable = false)
    private Instant created;

    @Column(nullable = false)
    private Instant modified;

    //@PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.created == null) this.created = now;
        if (this.modified == null) this.modified = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.modified = Instant.now();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PaymentExtra {
        private String fieldName;
        private Double fieldAmount;
    }
}
