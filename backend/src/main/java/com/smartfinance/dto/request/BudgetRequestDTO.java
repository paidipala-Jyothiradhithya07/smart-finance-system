package com.smartfinance.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record BudgetRequestDTO(

        @NotNull(message = "Category ID is required")
        Long categoryId,

        @NotNull(message = "Budget year is required")
        @Min(value = 2000, message = "Year must be at least 2000")
        @Max(value = 2100, message = "Year must be at most 2100")
        Integer budgetYear,

        @NotNull(message = "Budget month is required")
        @Min(value = 1, message = "Month must be between 1 and 12")
        @Max(value = 12, message = "Month must be between 1 and 12")
        Integer budgetMonth,

        @NotNull(message = "Amount is required")
        @Positive(message = "Budget amount must be greater than zero")
        @Digits(integer = 13, fraction = 2, message = "Amount can have at most 13 digits and 2 decimal places")
        BigDecimal amount) {
}
