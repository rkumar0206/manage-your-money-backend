package com.rtb.manageyourmoneybackend.renters.controller;

import com.rksdev.security.web.CurrentUserId;
import com.rtb.manageyourmoneybackend.expense.filter.DateRangePreset;
import com.rtb.manageyourmoneybackend.renters.dto.PropertyRequest;
import com.rtb.manageyourmoneybackend.renters.dto.PropertyResponse;
import com.rtb.manageyourmoneybackend.renters.service.PropertyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/properties")
@RequiredArgsConstructor
@Tag(name = "Properties", description = "Endpoints for managing rental properties")
public class PropertyController {

    private final PropertyService propertyService;

    @PostMapping
    @Operation(summary = "Create a new property")
    public ResponseEntity<PropertyResponse> createProperty(
            @CurrentUserId Long userId,
            @Valid @RequestBody PropertyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(propertyService.createProperty(userId, request));
    }

    @GetMapping
    @Operation(summary = "Get all properties with dynamic revenue")
    public ResponseEntity<List<PropertyResponse>> getAllProperties(
            @CurrentUserId Long userId,
            @RequestParam(required = false, defaultValue = "ALL_TIME") DateRangePreset dateRange) {
        return ResponseEntity.ok(propertyService.getAllProperties(userId, dateRange));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a specific property by ID")
    public ResponseEntity<PropertyResponse> getProperty(
            @CurrentUserId Long userId,
            @PathVariable Long id,
            @RequestParam(required = false, defaultValue = "ALL_TIME") DateRangePreset dateRange
    ) {
        return ResponseEntity.ok(propertyService.getPropertyById(userId, id, dateRange));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing property")
    public ResponseEntity<PropertyResponse> updateProperty(
            @CurrentUserId Long userId,
            @PathVariable Long id,
            @Valid @RequestBody PropertyRequest request) {
        return ResponseEntity.ok(propertyService.updateProperty(userId, id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a property and all associated renters/payments")
    public ResponseEntity<Void> deleteProperty(
            @CurrentUserId Long userId,
            @PathVariable Long id) {
        propertyService.deleteProperty(userId, id);
        return ResponseEntity.noContent().build();
    }
}