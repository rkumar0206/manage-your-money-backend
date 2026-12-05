package com.rtb.manageyourmoneybackend.renters.service;

import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentPrefillResponse;
import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentRequest;
import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentResponse;

import java.util.List;

public interface RenterPaymentService {
    RenterPaymentResponse createPayment(Long userId, RenterPaymentRequest request);
    RenterPaymentResponse generateBill(Long userId, RenterPaymentRequest request, String mode);
    List<RenterPaymentResponse> getPaymentsForRenter(Long userId, Long renterId);
    RenterPaymentPrefillResponse getPrefillData(Long userId, Long renterId);
    RenterPaymentResponse updatePayment(Long userId, Long paymentId, RenterPaymentRequest request);
    void deletePayment(Long userId, Long paymentId);
    RenterPaymentResponse getPaymentById(Long userId, Long paymentId);
}