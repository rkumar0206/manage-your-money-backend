package com.rtb.manageyourmoneybackend.renters.models;

import java.math.BigDecimal;

public record CalculationResult(BigDecimal elecDiffReading, BigDecimal elecTotalBill, BigDecimal netDemand) {}

