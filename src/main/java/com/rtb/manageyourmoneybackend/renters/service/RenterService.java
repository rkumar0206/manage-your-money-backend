package com.rtb.manageyourmoneybackend.renters.service;

import com.rtb.manageyourmoneybackend.common.model.SimpleMessageResponse;
import com.rtb.manageyourmoneybackend.renters.dto.RenterRequest;
import com.rtb.manageyourmoneybackend.renters.dto.RenterResponse;
import com.rtb.manageyourmoneybackend.renters.enums.RenterStatus;

import java.util.List;
import java.util.Map;

public interface RenterService {
    RenterResponse createRenter(Long userId, RenterRequest request);
    List<RenterResponse> getAllRenters(Long userId, Long propertyId);
    SimpleMessageResponse changeRenterStatus(Long userId, Long renterId);
    RenterResponse getRenterById(Long userId, Long renterId);
    RenterResponse updateRenter(Long userId, Long renterId, RenterRequest request);
    void deleteRenter(Long userId, Long renterId);
}