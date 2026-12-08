package com.smartfinance.analysis;

import java.math.BigDecimal;

public record CategoryAmount(Long categoryId, String category, BigDecimal amount) {
}