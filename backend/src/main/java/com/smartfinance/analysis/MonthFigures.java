package com.smartfinance.analysis;

import java.math.BigDecimal;
import java.util.List;

/** What the generator needs to know about one month. Debit categories only. */
public record MonthFigures(
        int year,
        int month,
        String label,
        BigDecimal income,
        BigDecimal expense,
        BigDecimal savings,
        List<CategoryAmount> expenseCategories) {
}