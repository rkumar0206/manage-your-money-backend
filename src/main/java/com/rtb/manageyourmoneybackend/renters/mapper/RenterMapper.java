package com.rtb.manageyourmoneybackend.renters.mapper;

import com.rtb.manageyourmoneybackend.renters.dto.RenterRequest;
import com.rtb.manageyourmoneybackend.renters.dto.RenterResponse;
import com.rtb.manageyourmoneybackend.renters.entity.Renter;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface RenterMapper {

    // Maps propertyId from DTO to the nested Property entity ID
    @Mapping(source = "propertyId", target = "property.id")
    @Mapping(target = "user", ignore = true)
    @Mapping(target = "firestoreKey", ignore = true)
    @Mapping(target = "renterId", ignore = true)
    @Mapping(target = "renterPassword", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "synced", ignore = true)
    @Mapping(target = "created", ignore = true)
    @Mapping(target = "modified", ignore = true)
    Renter toEntity(RenterRequest request);

    // Maps nested Property fields back to the flat DTO
    @Mapping(source = "property.id", target = "propertyId")
    @Mapping(source = "property.name", target = "propertyName")
    @Mapping(target = "dueOrAdvanceAmount", ignore = true)
    @Mapping(target = "lastPaymentDate", ignore = true)
    @Mapping(target = "totalPaymentAmount", ignore = true)
    RenterResponse toResponse(Renter renter);

    // Used for updating an existing entity without overwriting the ID or Audit fields
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "user", ignore = true)
    @Mapping(target = "created", ignore = true)
    @Mapping(target = "modified", ignore = true)
    @Mapping(target = "firestoreKey", ignore = true)
    @Mapping(target = "synced", ignore = true)
    @Mapping(target = "renterId", ignore = true)
    @Mapping(target = "renterPassword", ignore = true)
    @Mapping(source = "propertyId", target = "property.id")
    void updateEntityFromRequest(RenterRequest request, @MappingTarget Renter renter);
}