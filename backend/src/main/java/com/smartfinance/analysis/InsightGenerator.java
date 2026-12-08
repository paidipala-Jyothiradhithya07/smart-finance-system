package com.smartfinance.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure and deterministic. BigDecimal only, no Spring, no database.
 * Facts are calculated only from the user's own figures. Suggestions are empty in version 1.
 * previous == null means "no data for the previous month": every comparison is skipped.
 * A percentage is left out when the previous value is zero.
 */
public final class InsightGenerator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private InsightGenerator() {
    }

    public static InsightResult generate(MonthFigures current, MonthFigures previous,
                                         BigDecimal averageMonthlyExpense) {
        if (current == null) {
            throw new IllegalArgumentException("current month is required");
        }

        List<Insight> facts = new ArrayList<>();
        facts.add(savingsFact(current));

        CategoryAmount top = topCategory(current.expenseCategories());
        if (top != null && current.expense().signum() > 0) {
            facts.add(topCategoryFact(current, top));
        }

        if (previous != null) {
            facts.add(expenseComparisonFact(current, previous));
            if (top != null) {
                Insight change = categoryChangeFact(current, previous, top);
                if (change != null) {
                    facts.add(change);
                }
            }
        }

        if (averageMonthlyExpense != null) {
            facts.add(averageExpenseFact(averageMonthlyExpense));
        }

        return new InsightResult(List.copyOf(facts), List.of());
    }

    // ---------- facts ----------

    private static Insight savingsFact(MonthFigures m) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("label", m.label());
        values.put("income", m.income());
        values.put("expense", m.expense());
        values.put("savings", m.savings());

        String message;
        if (m.savings().signum() > 0) {
            values.put("direction", "SURPLUS");
            message = "In " + m.label() + " your income was higher than your expenses by "
                    + plain(m.savings()) + ".";
        } else if (m.savings().signum() < 0) {
            values.put("direction", "DEFICIT");
            message = "In " + m.label() + " your expenses were higher than your income by "
                    + plain(m.savings().negate()) + ".";
        } else {
            values.put("direction", "BREAK_EVEN");
            message = "In " + m.label() + " your income and expenses were equal.";
        }
        return new Insight("SAVINGS_THIS_MONTH", message, values);
    }

    private static Insight topCategoryFact(MonthFigures m, CategoryAmount top) {
        BigDecimal share = percentOf(top.amount(), m.expense());
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("label", m.label());
        values.put("categoryId", top.categoryId());
        values.put("category", top.category());
        values.put("amount", top.amount());
        values.put("percentage", share);
        return new Insight("TOP_EXPENSE_CATEGORY",
                top.category() + " was your biggest expense in " + m.label() + ": "
                        + share.toPlainString() + "% of your spending.",
                values);
    }

    private static Insight expenseComparisonFact(MonthFigures current, MonthFigures previous) {
        BigDecimal change = current.expense().subtract(previous.expense());
        String direction = directionOf(change);

        Map<String, Object> values = new LinkedHashMap<>();
        values.put("label", current.label());
        values.put("previousLabel", previous.label());
        values.put("currentExpense", current.expense());
        values.put("previousExpense", previous.expense());
        values.put("change", change);
        values.put("direction", direction);

        String percentText = "";
        if (previous.expense().signum() > 0) {
            BigDecimal percent = percentOf(change.abs(), previous.expense());
            values.put("percent", percent);
            percentText = " (" + percent.toPlainString() + "%)";
        }

        String message;
        if ("SAME".equals(direction)) {
            message = "Your expenses in " + current.label() + " were the same as in "
                    + previous.label() + ".";
        } else {
            message = "Your expenses in " + current.label() + " were "
                    + ("UP".equals(direction) ? "higher" : "lower") + " than in "
                    + previous.label() + " by " + plain(change.abs()) + percentText + ".";
        }
        return new Insight("EXPENSE_VS_PREVIOUS_MONTH", message, values);
    }

    // Returns null when the category had no spending last month (nothing to compare with)
    private static Insight categoryChangeFact(MonthFigures current, MonthFigures previous, CategoryAmount top) {
        CategoryAmount before = null;
        if (previous.expenseCategories() != null) {
            for (CategoryAmount c : previous.expenseCategories()) {
                if (Objects.equals(c.categoryId(), top.categoryId())) {
                    before = c;
                    break;
                }
            }
        }
        if (before == null || before.amount().signum() <= 0) {
            return null;
        }

        BigDecimal change = top.amount().subtract(before.amount());
        String direction = directionOf(change);
        BigDecimal percent = percentOf(change.abs(), before.amount());

        Map<String, Object> values = new LinkedHashMap<>();
        values.put("categoryId", top.categoryId());
        values.put("category", top.category());
        values.put("currentAmount", top.amount());
        values.put("previousAmount", before.amount());
        values.put("change", change);
        values.put("percent", percent);
        values.put("direction", direction);

        String message;
        if ("SAME".equals(direction)) {
            message = top.category() + " spending stayed the same as in " + previous.label() + ".";
        } else {
            message = top.category() + " spending was " + ("UP".equals(direction) ? "up " : "down ")
                    + percent.toPlainString() + "% compared with " + previous.label() + ".";
        }
        return new Insight("TOP_CATEGORY_CHANGE", message, values);
    }

    private static Insight averageExpenseFact(BigDecimal average) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("averageMonthlyExpense", average);
        return new Insight("AVERAGE_MONTHLY_EXPENSE",
                "Your average monthly expenses are " + plain(average) + ".", values);
    }

    // ---------- helpers ----------

    // Largest amount wins. A tie goes to the name that comes first alphabetically.
    private static CategoryAmount topCategory(List<CategoryAmount> categories) {
        if (categories == null) {
            return null;
        }
        return categories.stream()
                .filter(c -> c.amount() != null && c.amount().signum() > 0)
                .min(Comparator.comparing(CategoryAmount::amount).reversed()
                        .thenComparing(CategoryAmount::category, String.CASE_INSENSITIVE_ORDER))
                .orElse(null);
    }

    private static String directionOf(BigDecimal change) {
        if (change.signum() > 0) {
            return "UP";
        }
        return change.signum() < 0 ? "DOWN" : "SAME";
    }

    // part * 100 / whole, scale 2, HALF_UP. The caller makes sure whole is not zero.
    private static BigDecimal percentOf(BigDecimal part, BigDecimal whole) {
        return part.multiply(HUNDRED).divide(whole, 2, RoundingMode.HALF_UP);
    }

    // Amount as plain text with two decimals, no currency (the frontend formats money from "values")
    private static String plain(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}