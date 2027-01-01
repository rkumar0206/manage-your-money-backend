package com.rtb.manageyourmoneybackend.recurring.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CategoryMonthlyAmountDTO {

    private Long categoryId;
    private String categoryName;
    private BigDecimal monthlyAmount;
}