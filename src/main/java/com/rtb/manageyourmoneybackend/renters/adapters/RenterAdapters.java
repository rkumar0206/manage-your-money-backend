package com.rtb.manageyourmoneybackend.renters.adapters;

import com.rtb.manageyourmoneybackend.firebase.models.renter.PropertyItem;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterItem;
import com.rtb.manageyourmoneybackend.firebase.models.renter.RenterPaymentItem;
import com.rtb.manageyourmoneybackend.renters.entity.Property;
import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import com.rtb.manageyourmoneybackend.renters.enums.BillPeriodType;
import com.rtb.manageyourmoneybackend.renters.enums.RenterStatus;
import com.rtb.manageyourmoneybackend.user.model.UserEntity;

import java.math.BigDecimal;
import java.time.Instant;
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
                renter.getStatus().equals(RenterStatus.INACTIVE) ? "INACVTIVE" : renter.getStatus().toString(),
                false,
                null,
                "true",
                renter.getCreated().toEpochMilli(),
                uid
        );
    }

    public static RenterPaymentItem renterPaymentToRenterPaymentItem(String renterFirestoreKey, RenterPayment payment, String uid) {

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
                payment.isElectricityBillIncluded() ? new RenterPaymentItem.ElectricityBillInfo(
                        payment.getElecCurrentReading().doubleValue(),
                        payment.getElecDiffReading().doubleValue(),
                        payment.getElecPreviousReading().doubleValue(),
                        payment.getElecRate().doubleValue(),
                        payment.getElecTotalBill().doubleValue()
                ) : null,
                extra,
                payment.getExtras(),
                payment.getHouseRent().doubleValue(),
                payment.getModified().toEpochMilli(),
                payment.getNetDemand().doubleValue(),
                payment.getNote() == null ? "" : payment.getNote(),
                payment.getParkingRent().doubleValue(),
                renterFirestoreKey,
                false,
                null,
                true,
                uid
        );
    }

    public static Property propertyItemToProperty(PropertyItem item, UserEntity userRef) {
        if (item == null) {
            return null;
        }

        Property property = new Property();
        property.setFirestoreKey(item.getKey());
        property.setName(item.getName());
        property.setAddress(item.getAddress());
        property.setCreated(item.getCreated());
        property.setModified(item.getModified());
        property.setUser(userRef);
        return property;
    }

    public static Renter renterItemToRenter(RenterItem item, UserEntity userRef) {
        if (item == null) {
            return null;
        }

        Renter renter = new Renter();
        renter.setFirestoreKey(item.getKey());
        renter.setEmailId(item.getEmailId());
        renter.setImageUrl(item.getImageUrl());
        renter.setMobileNumber(item.getMobileNumber());
        renter.setName(item.getName());
        renter.setNoOfFamilyMembers(item.getNoOfFamilyMembers());
        renter.setOccupation(item.getOccupation());
        renter.setDocuments(item.getDocuments());
        renter.setRenterId(item.getRenterId());
        renter.setRenterPassword(item.getRenterPassword());
        renter.setRoomNumber(item.getRoomNumber());

        if (item.getStatus() != null) {
            renter.setStatus(RenterStatus.valueOf(
                    item.getStatus().equals("INACVTIVE") ? "INACTIVE" : item.getStatus()
            ));
        }

        renter.setCreated(Instant.ofEpochMilli(item.getTimeStamp()));
        renter.setModified(Instant.ofEpochMilli(item.getModified()));

        renter.setUser(userRef);
        return renter;
    }

    public static RenterPayment renterPaymentItemToRenterPayment(RenterPaymentItem item, UserEntity userRef) {
        if (item == null) {
            return null;
        }

        RenterPayment payment = new RenterPayment();
        payment.setFirestoreKey(item.getKey());
        payment.setAmountPaid(BigDecimal.valueOf(item.getAmountPaid()));
        payment.setCurrencySymbol(item.getCurrencySymbol());
        payment.setElectricityBillIncluded(item.isElectricityBillIncluded());

        RenterPaymentItem.BillPeriodInfo periodInfo = item.getBillPeriodInfo();
        if (periodInfo != null) {
            if (periodInfo.getBillPeriodType() != null) {
                payment.setBillPeriodType(BillPeriodType.valueOf(periodInfo.getBillPeriodType()));
            }
            payment.setBillYear(periodInfo.getBillYear());

            RenterPaymentItem.RenterBillDateType dateType = periodInfo.getRenterBillDateType();
            if (dateType != null) {
                payment.setFromDate(Instant.ofEpochMilli(dateType.getFromBillDate()));
                payment.setToDate(Instant.ofEpochMilli(dateType.getToBillDate()));
                payment.setNumberOfDays(dateType.getNumberOfDays());
            }

            RenterPaymentItem.RenterBillMonthType monthType = periodInfo.getRenterBillMonthType();
            if (monthType != null) {
                payment.setFromMonth(monthType.getForBillMonth());
                payment.setFromYear(monthType.getForBillYear());
                payment.setNumberOfMonths(monthType.getNumberOfMonths());
                payment.setToMonth(monthType.getToBillMonth());
                payment.setToYear(monthType.getToBillYear());
            }
        }

        RenterPaymentItem.ElectricityBillInfo elecInfo = item.getElectricityBillInfo();
        if (elecInfo != null) {
            payment.setElecCurrentReading(BigDecimal.valueOf(elecInfo.getCurrentReading()));
            payment.setElecDiffReading(BigDecimal.valueOf(elecInfo.getDifferenceInReading()));
            payment.setElecPreviousReading(BigDecimal.valueOf(elecInfo.getPreviousReading()));
            payment.setElecRate(BigDecimal.valueOf(elecInfo.getRate()));
            payment.setElecTotalBill(BigDecimal.valueOf(elecInfo.getTotalElectricBill()));
        }

        if (item.getPaymentExtras() != null) {
            payment.setExtras(item.getPaymentExtras());
        }

        payment.setHouseRent(BigDecimal.valueOf(item.getHouseRent()));
        payment.setCreated(Instant.ofEpochMilli(item.getCreated()));
        payment.setModified(Instant.ofEpochMilli(item.getModified()));
        payment.setNetDemand(BigDecimal.valueOf(item.getNetDemand()));
        payment.setNote(item.getNote());
        payment.setParkingRent(BigDecimal.valueOf(item.getParkingRent()));
        payment.setUser(userRef);
        return payment;
    }

    private static RenterPayment.PaymentExtra combineExtras(List<RenterPayment.PaymentExtra> extras, String delimiter) {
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
