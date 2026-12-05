package com.rtb.manageyourmoneybackend.renters.controller;

import com.rksdev.security.web.CurrentUserId;
import com.rtb.manageyourmoneybackend.common.model.SimpleMessageResponse;
import com.rtb.manageyourmoneybackend.renters.dto.RenterRequest;
import com.rtb.manageyourmoneybackend.renters.dto.RenterResponse;
import com.rtb.manageyourmoneybackend.renters.service.RenterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/renters")
@RequiredArgsConstructor
@Tag(name = "Renters", description = "Endpoints for managing tenants/renters")
public class RenterController {

    private final RenterService renterService;

    @PostMapping
    @Operation(summary = "Create a new renter")
    public ResponseEntity<RenterResponse> createRenter(
            @CurrentUserId Long userId,
            @Valid @RequestBody RenterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(renterService.createRenter(userId, request));
    }

    @GetMapping
    @Operation(summary = "Get all renters, optionally filtered by property")
    public ResponseEntity<List<RenterResponse>> getAllRenters(
            @CurrentUserId Long userId,
            @RequestParam(required = false) Long propertyId) {
        return ResponseEntity.ok(renterService.getAllRenters(userId, propertyId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a specific renter by ID")
    public ResponseEntity<RenterResponse> getRenter(
            @CurrentUserId Long userId,
            @PathVariable Long id) {
        return ResponseEntity.ok(renterService.getRenterById(userId, id));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Change renter status")
    public ResponseEntity<SimpleMessageResponse> updateRenterStatus(
            @CurrentUserId Long userId,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(renterService.changeRenterStatus(userId, id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing renter")
    public ResponseEntity<RenterResponse> updateRenter(
            @CurrentUserId Long userId,
            @PathVariable Long id,
            @Valid @RequestBody RenterRequest request) {
        return ResponseEntity.ok(renterService.updateRenter(userId, id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a renter")
    public ResponseEntity<Void> deleteRenter(
            @CurrentUserId Long userId,
            @PathVariable Long id) {
        renterService.deleteRenter(userId, id);
        return ResponseEntity.noContent().build();
    }
}