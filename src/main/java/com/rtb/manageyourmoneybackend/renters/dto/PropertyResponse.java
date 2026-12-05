package com.rtb.manageyourmoneybackend.renters.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PropertyResponse {
    private Long id;
    private String name;
    private String address;
    private Instant created;
    private Instant modified;
    private Long totalRenters;
    private BigDecimal totalRevenue;
}