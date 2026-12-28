package com.rtb.manageyourmoneybackend.renters.mapper;

import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentRequest;
import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentResponse;
import com.rtb.manageyourmoneybackend.renters.entity.RenterPayment;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface RenterPaymentMapper {

    @Mapping(source = "renter.id", target = "renterId")
    @Mapping(source = "renter.name", target = "renterName")
    @Mapping(source = "renter.roomNumber", target = "roomNumber")
    @Mapping(target = "currentDueOrAdvance", ignore = true)
    RenterPaymentResponse toResponse(RenterPayment payment);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "user", ignore = true)
    @Mapping(target = "renter", ignore = true)
    @Mapping(target = "firestoreKey", ignore = true)
    @Mapping(target = "created", ignore = true)
    @Mapping(target = "modified", ignore = true)
    @Mapping(target = "synced", ignore = true)
    @Mapping(target = "netDemand", ignore = true)
    @Mapping(target = "elecDiffReading", ignore = true)
    @Mapping(target = "elecTotalBill", ignore = true)
    @Mapping(target = "numberOfMonths",  ignore = true)
    @Mapping(target = "numberOfDays", ignore = true)
    @Mapping(target = "previousDueOrAdvance", ignore = true)
    void updateEntityFromRequest(RenterPaymentRequest request, @MappingTarget RenterPayment payment);
}