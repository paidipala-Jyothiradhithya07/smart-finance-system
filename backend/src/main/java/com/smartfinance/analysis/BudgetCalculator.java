	package com.smartfinance.analysis;

	import java.math.BigDecimal;
	import java.math.RoundingMode;

	/*
	 * Pure budget maths. BigDecimal only, no Spring, no database.
	 * remaining = budget - spent (can be negative)
	 * percentUsed = spent * 100 / budget, scale 2, HALF_UP
	 * status: below warningPercent = OK, from warningPercent up to 100 = WARNING, above 100 = EXCEEDED
	 * The status is decided from the exact amounts, not from the rounded percentage.
	 */
	public final class BudgetCalculator {

	    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	    private BudgetCalculator() {
	    }

	    public static BudgetProgressResult calculate(BigDecimal budget, BigDecimal spent, BigDecimal warningPercent) {
	        if (budget == null || spent == null || warningPercent == null) {
	            throw new IllegalArgumentException("budget, spent and warningPercent are required");
	        }
	        if (budget.signum() <= 0) {
	            throw new IllegalArgumentException("budget must be greater than zero");
	        }
	        if (spent.signum() < 0) {
	            throw new IllegalArgumentException("spent must not be negative");
	        }

	        BigDecimal remaining = budget.subtract(spent);
	        BigDecimal spentTimes100 = spent.multiply(HUNDRED);
	        BigDecimal percentUsed = spentTimes100.divide(budget, 2, RoundingMode.HALF_UP);

	        BudgetStatus status;
	        if (spent.compareTo(budget) > 0) {
	            status = BudgetStatus.EXCEEDED;
	        } else if (spentTimes100.compareTo(warningPercent.multiply(budget)) >= 0) {
	            status = BudgetStatus.WARNING;
	        } else {
	            status = BudgetStatus.OK;
	        }

	        return new BudgetProgressResult(budget, spent, remaining, percentUsed, status);
	    }
	}
