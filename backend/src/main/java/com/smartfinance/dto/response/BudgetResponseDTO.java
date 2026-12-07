package com.smartfinance.dto.response;

import java.math.BigDecimal;

import com.smartfinance.analysis.BudgetStatus;

public record BudgetResponseDTO(
        Long id,
        Long categoryId,
        String categoryName,
        int year,
        int month,
        BigDecimal budget,
        BigDecimal spent,
        BigDecimal remaining,
        BigDecimal percentUsed,
        BudgetStatus status) {
}