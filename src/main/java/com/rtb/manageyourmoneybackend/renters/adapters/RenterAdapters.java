package com.rtb.manageyourmoneybackend.renters.adapters;

import com.rtb.manageyourmoneybackend.firebase.models.renter.PropertyItem;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterItem;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterPaymentItem;
import com.rtb.manageyourmoneybackend.renters.entity.Property;
import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import com.rtb.manageyourmoneybackend.renters.enums.BillPeriodType;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public class RenterAdapters {

    public static PropertyItem propertyToPropertyItem(Property property, String uid) {

        return new PropertyItem(
                property.getFirestoreKey(),
                property.getName(),
                property.getAddress(),
                property.getCreated(),
                property.getModified(),
                uid
        );
    }

    public static RenterItem renterToRenterItem(
            Renter renter,
            Property property,
            double dueOrAdvanceAmount,
            String uid
    ) {

        return new RenterItem(
                renter.getFirestoreKey(), property.getFirestoreKey(),
                property.getAddress() ==  null ? "" : property.getAddress(),
                dueOrAdvanceAmount,
                renter.getEmailId(),
                renter.getImageUrl() == null ? "" : renter.getImageUrl(),
                renter.getMobileNumber() == null ? "999999999" : renter.getMobileNumber(),
                renter.getModified().toEpochMilli(),
                renter.getName(),
                renter.getNoOfFamilyMembers() == null ? 0 : renter.getNoOfFamilyMembers(),
                renter.getOccupation() == null ? "" : renter.getOccupation(),
                (renter.getDocuments() != null && !renter.getDocuments().isEmpty()) ? renter.getDocuments().getFirst().getDocumentName() : null,
                (renter.getDocuments() != null && !renter.getDocuments().isEmpty()) ? renter.getDocuments().getFirst().getDocumentValue() : null,
                renter.getDocuments(),
                renter.getRenterId(),
                renter.getRenterPassword(),
                renter.getRoomNumber(),
                renter.getStatus().toString(),
                false,
                null,
                "true",
                renter.getCreated().toEpochMilli(),
                uid
        );
    }

    public static RenterPaymentItem renterPaymentToRenterPaymentItem(Renter renter, RenterPayment payment, String uid) {

        RenterPaymentItem.RenterBillDateType billDateType = null;
        RenterPaymentItem.RenterBillMonthType billMonthType = null;

        if (payment.getBillPeriodType() == BillPeriodType.BY_DATE) {

            billDateType = new RenterPaymentItem.RenterBillDateType(
                    payment.getFromDate().toEpochMilli(),
                    payment.getToDate().toEpochMilli(),
                    payment.getNumberOfDays()
            );
        }else {
            billMonthType = new RenterPaymentItem.RenterBillMonthType(
                    payment.getFromMonth(),
                    payment.getFromYear(),
                    payment.getNumberOfMonths(),
                    payment.getToMonth(),
                    payment.getToYear()
            );
        }

        RenterPayment.PaymentExtra extra = null;

        if (payment.getExtras() != null && !payment.getExtras().isEmpty()) {
            extra = combineExtras(payment.getExtras(), "+");
        }

        return new RenterPaymentItem(
                payment.getFirestoreKey(),
                payment.getAmountPaid().doubleValue(),
                new RenterPaymentItem.BillPeriodInfo(
                        payment.getBillPeriodType().toString(),
                        payment.getBillYear() == null ? 0 : payment.getBillYear(),
                        billDateType,
                        billMonthType
                ),
                payment.getCreated().toEpochMilli(),
                payment.getCurrencySymbol() ==  null ? "" : payment.getCurrencySymbol(),
                payment.isElectricityBillIncluded(),
                new RenterPaymentItem.ElectricityBillInfo(
                        payment.getElecCurrentReading().doubleValue(),
                        payment.getElecDiffReading().doubleValue(),
                        payment.getElecPreviousReading().doubleValue(),
                        payment.getElecRate().doubleValue(),
                        payment.getElecTotalBill().doubleValue()
                ),
                extra,
                payment.getExtras(),
                payment.getHouseRent().doubleValue(),
                payment.getModified().toEpochMilli(),
                payment.getNetDemand().doubleValue(),
                payment.getNote() == null ? "" : payment.getNote(),
                payment.getParkingRent().doubleValue(),
                renter.getFirestoreKey(),
                false,
                null,
                true,
                uid
        );
    }

    public static RenterPayment.PaymentExtra combineExtras(List<RenterPayment.PaymentExtra> extras, String delimiter) {
        RenterPayment.PaymentExtra result = new RenterPayment.PaymentExtra();
        if (extras == null || extras.isEmpty()) {
            result.setFieldName("");
            result.setFieldAmount(0.0);
            return result;
        }

        String combinedNames = extras.stream()
                .map(RenterPayment.PaymentExtra::getFieldName)
                .filter(name -> name != null && !name.isEmpty())
                .collect(Collectors.joining(delimiter));

        double totalAmount = extras.stream()
                .map(RenterPayment.PaymentExtra::getFieldAmount)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .sum();

        result.setFieldName(combinedNames);
        result.setFieldAmount(totalAmount);
        return result;
    }
}
