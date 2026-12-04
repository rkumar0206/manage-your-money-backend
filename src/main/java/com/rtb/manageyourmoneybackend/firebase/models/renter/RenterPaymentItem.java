package com.rtb.manageyourmoneybackend.firebase.models.renter;

import com.rtb.manageyourmoneybackend.firebase.annotations.FirestoreCollection;
import com.rtb.manageyourmoneybackend.firebase.annotations.FirestoreId;
import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@FirestoreCollection("RenterPayments")
public class RenterPaymentItem {

    @FirestoreId
    private String key;

    public double amountPaid;
    public BillPeriodInfo billPeriodInfo;
    public long created;
    public String currencySymbol;
    public boolean electricityBillIncluded;
    public ElectricityBillInfo electricityBillInfo;
    public RenterPayment.PaymentExtra extras;
    public List<RenterPayment.PaymentExtra> paymentExtras; // not for android
    public double houseRent;
    public long modified;
    public double netDemand;
    public String note;
    public double parkingRent;
    public String renterKey;
    public boolean supportingDocAdded;
    public Object supportingDocument;
    public boolean synced;
    public String uid;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BillPeriodInfo {
        public String billPeriodType;
        public int billYear;
        public RenterBillDateType renterBillDateType;
        public RenterBillMonthType renterBillMonthType;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RenterBillMonthType {
        public int forBillMonth;
        public int forBillYear;
        public int numberOfMonths;
        public int toBillMonth;
        public int toBillYear;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RenterBillDateType {
        public long fromBillDate;
        public long toBillDate;
        public int numberOfDays;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ElectricityBillInfo {
        public double currentReading;
        public double differenceInReading;
        public double previousReading;
        public double rate;
        public double totalElectricBill;
    }
}
