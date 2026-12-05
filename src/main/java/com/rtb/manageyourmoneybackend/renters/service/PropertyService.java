package com.rtb.manageyourmoneybackend.renters.service;

import com.rtb.manageyourmoneybackend.expense.filter.DateRangePreset;
import com.rtb.manageyourmoneybackend.renters.dto.PropertyRequest;
import com.rtb.manageyourmoneybackend.renters.dto.PropertyResponse;

import java.util.List;

public interface PropertyService {
    PropertyResponse createProperty(Long userId, PropertyRequest request);
    List<PropertyResponse> getAllProperties(Long userId, DateRangePreset dateRange);
    PropertyResponse getPropertyById(Long userId, Long propertyId, DateRangePreset dateRange);
    PropertyResponse updateProperty(Long userId, Long propertyId, PropertyRequest request);
    void deleteProperty(Long userId, Long propertyId);
}