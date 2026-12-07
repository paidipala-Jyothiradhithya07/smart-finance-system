package com.smartfinance.dto.response;

import java.math.BigDecimal;
import java.util.List;

import com.smartfinance.analysis.BudgetStatus;

public record BudgetListResponseDTO(
        int year,
        int month,
        List<BudgetResponseDTO> budgets,
        BigDecimal totalBudget,
        BigDecimal totalSpent,
        BigDecimal totalRemaining,
        BigDecimal overallPercentUsed,
        BudgetStatus overallStatus) {
}