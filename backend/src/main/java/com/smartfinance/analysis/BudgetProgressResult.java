package com.smartfinance.analysis;

import java.math.BigDecimal;

public record BudgetProgressResult(
        BigDecimal budget,
        BigDecimal spent,
        BigDecimal remaining,
        BigDecimal percentUsed,
        BudgetStatus status) {
}