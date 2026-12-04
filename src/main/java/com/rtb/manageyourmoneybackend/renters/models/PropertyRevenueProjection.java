package com.rtb.manageyourmoneybackend.renters.models;

import java.math.BigDecimal;

public interface PropertyRevenueProjection {
    Long getPropertyId();
    BigDecimal getTotalRevenue();
}