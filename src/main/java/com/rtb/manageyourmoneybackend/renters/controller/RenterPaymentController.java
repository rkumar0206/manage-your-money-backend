package com.rtb.manageyourmoneybackend.renters.controller;

import com.rksdev.security.web.CurrentUserId;
import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentPrefillResponse;
import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentRequest;
import com.rtb.manageyourmoneybackend.renters.dto.RenterPaymentResponse;
import com.rtb.manageyourmoneybackend.renters.service.RenterPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/renter-payments")
@RequiredArgsConstructor
@Tag(name = "Renter Payments", description = "Endpoints for managing rent and utility payments")
public class RenterPaymentController {

    private final RenterPaymentService paymentService;

    @PostMapping
    @Operation(summary = "Create a new rent payment record")
    public ResponseEntity<RenterPaymentResponse> createPayment(
            @CurrentUserId Long userId,
            @Valid @RequestBody RenterPaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.createPayment(userId, request));
    }

    @PostMapping("/bill")
    @Operation(summary = "Generate bill before adding it to the database")
    public ResponseEntity<RenterPaymentResponse> generateBill(
            @CurrentUserId Long userId,
            @Valid @RequestBody RenterPaymentRequest request,
            @RequestParam(defaultValue = "ADD") String mode,
            @RequestParam(required = false) Long paymentId) {
        return ResponseEntity.ok(paymentService.generateBill(userId, request, mode));
    }

    @GetMapping("/renter/{renterId}")
    @Operation(summary = "Get payment history for a specific renter")
    public ResponseEntity<List<RenterPaymentResponse>> getPaymentsForRenter(
            @CurrentUserId Long userId,
            @PathVariable Long renterId) {
        return ResponseEntity.ok(paymentService.getPaymentsForRenter(userId, renterId));
    }

    @GetMapping("/{paymentId}")
    @Operation(summary = "Get a specific payment by ID")
    public ResponseEntity<RenterPaymentResponse> getPaymentById(
            @CurrentUserId Long userId,
            @PathVariable Long paymentId) {
        return ResponseEntity.ok(paymentService.getPaymentById(userId, paymentId));
    }

    @GetMapping("/prefill/{renterId}")
    @Operation(summary = "Get pre-filled data for the next payment")
    public ResponseEntity<RenterPaymentPrefillResponse> getPrefillData(
            @CurrentUserId Long userId,
            @PathVariable Long renterId) {
        return ResponseEntity.ok(paymentService.getPrefillData(userId, renterId));
    }

    @PutMapping("/{paymentId}")
    @Operation(summary = "Update the latest payment (LIFO constraint)")
    public ResponseEntity<RenterPaymentResponse> updatePayment(
            @CurrentUserId Long userId,
            @PathVariable Long paymentId,
            @Valid @RequestBody RenterPaymentRequest request) {
        return ResponseEntity.ok(paymentService.updatePayment(userId, paymentId, request));
    }

    @DeleteMapping("/{paymentId}")
    @Operation(summary = "Delete a payment (LIFO constraint: newest only)")
    public ResponseEntity<Void> deletePayment(
            @CurrentUserId Long userId,
            @PathVariable Long paymentId) {
        paymentService.deletePayment(userId, paymentId);
        return ResponseEntity.noContent().build();
    }
}