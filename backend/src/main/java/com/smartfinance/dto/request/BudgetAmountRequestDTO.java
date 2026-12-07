package com.smartfinance.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record BudgetAmountRequestDTO(

        @NotNull(message = "Amount is required")
        @Positive(message = "Budget amount must be greater than zero")
        @Digits(integer = 13, fraction = 2, message = "Amount can have at most 13 digits and 2 decimal places")
        BigDecimal amount) {
}