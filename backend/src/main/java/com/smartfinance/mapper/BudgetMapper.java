package com.smartfinance.mapper;

import com.smartfinance.analysis.BudgetProgressResult;
import com.smartfinance.dto.response.BudgetResponseDTO;
import com.smartfinance.entity.Budget;

public final class BudgetMapper {

    private BudgetMapper() {
    }

    // Call inside a transaction: the category is loaded lazily
    public static BudgetResponseDTO toResponse(Budget budget, BudgetProgressResult progress) {
        return new BudgetResponseDTO(
                budget.getId(),
                budget.getCategory().getId(),
                budget.getCategory().getName(),
                budget.getBudgetYear(),
                budget.getBudgetMonth(),
                progress.budget(),
                progress.spent(),
                progress.remaining(),
                progress.percentUsed(),
                progress.status());
    }
}