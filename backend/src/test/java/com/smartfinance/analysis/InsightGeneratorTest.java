package com.smartfinance.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class InsightGeneratorTest {

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    private static CategoryAmount cat(long id, String name, String amount) {
        return new CategoryAmount(id, name, bd(amount));
    }

    private static MonthFigures month(String label, String income, String expense, CategoryAmount... cats) {
        BigDecimal in = bd(income);
        BigDecimal out = bd(expense);
        return new MonthFigures(2026, 1, label, in, out, in.subtract(out), List.of(cats));
    }

    private static Optional<Insight> find(InsightResult result, String code) {
        return result.facts().stream().filter(i -> i.code().equals(code)).findFirst();
    }

    @Test
    void surplusMonth() {
        MonthFigures jan = month("January 2026", "50000.00", "32000.00",
                cat(9, "Rent", "15000.00"), cat(6, "Food", "5030.00"));
        InsightResult r = InsightGenerator.generate(jan, null, null);

        Insight savings = find(r, "SAVINGS_THIS_MONTH").orElseThrow();
        assertThat(savings.values().get("direction")).isEqualTo("SURPLUS");
        assertThat(savings.message()).contains("18000.00");
    }

    @Test
    void negativeSavingsIsADeficit() {
        MonthFigures m = month("March 2026", "1000.00", "1500.00", cat(6, "Food", "1500.00"));
        InsightResult r = InsightGenerator.generate(m, null, null);

        Insight savings = find(r, "SAVINGS_THIS_MONTH").orElseThrow();
        assertThat(savings.values().get("direction")).isEqualTo("DEFICIT");
        assertThat(savings.message()).contains("500.00");
        assertThat(savings.message()).doesNotContain("-");
    }

    @Test
    void breakEvenMonth() {
        MonthFigures m = month("March 2026", "1000.00", "1000.00", cat(6, "Food", "1000.00"));
        Insight savings = find(InsightGenerator.generate(m, null, null), "SAVINGS_THIS_MONTH").orElseThrow();
        assertThat(savings.values().get("direction")).isEqualTo("BREAK_EVEN");
    }

    @Test
    void topCategoryShareIsRoundedHalfUp() {
        MonthFigures jan = month("January 2026", "50000.00", "32000.00",
                cat(9, "Rent", "15000.00"), cat(6, "Food", "5030.00"));
        Insight top = find(InsightGenerator.generate(jan, null, null), "TOP_EXPENSE_CATEGORY").orElseThrow();

        assertThat(top.values().get("category")).isEqualTo("Rent");
        // 15000 * 100 / 32000 = 46.875, rounded half up to 46.88
        assertThat((BigDecimal) top.values().get("percentage")).isEqualByComparingTo("46.88");
    }

    @Test
    void tieForTopCategoryGoesToTheFirstNameAlphabetically() {
        MonthFigures m = month("January 2026", "5000.00", "2000.00",
                cat(9, "Rent", "1000.00"), cat(6, "Food", "1000.00"));
        Insight top = find(InsightGenerator.generate(m, null, null), "TOP_EXPENSE_CATEGORY").orElseThrow();
        assertThat(top.values().get("category")).isEqualTo("Food");
    }

    @Test
    void noExpensesMeansNoTopCategory() {
        MonthFigures m = month("April 2026", "0.00", "0.00");
        InsightResult r = InsightGenerator.generate(m, null, null);
        assertThat(find(r, "TOP_EXPENSE_CATEGORY")).isEmpty();
        assertThat(find(r, "SAVINGS_THIS_MONTH")).isPresent();
    }

    @Test
    void missingPreviousMonthSkipsEveryComparison() {
        MonthFigures m = month("January 2026", "50000.00", "32000.00", cat(6, "Food", "5030.00"));
        InsightResult r = InsightGenerator.generate(m, null, null);
        assertThat(find(r, "EXPENSE_VS_PREVIOUS_MONTH")).isEmpty();
        assertThat(find(r, "TOP_CATEGORY_CHANGE")).isEmpty();
    }

    @Test
    void expensesUpComparedWithPreviousMonth() {
        MonthFigures prev = month("January 2026", "50000.00", "32000.00", cat(6, "Food", "5000.00"));
        MonthFigures cur = month("February 2026", "55000.00", "35000.00", cat(6, "Food", "5000.00"));
        Insight cmp = find(InsightGenerator.generate(cur, prev, null), "EXPENSE_VS_PREVIOUS_MONTH").orElseThrow();

        assertThat(cmp.values().get("direction")).isEqualTo("UP");
        assertThat((BigDecimal) cmp.values().get("change")).isEqualByComparingTo("3000.00");
        // 3000 * 100 / 32000 = 9.375, rounded half up to 9.38
        assertThat((BigDecimal) cmp.values().get("percent")).isEqualByComparingTo("9.38");
    }

    @Test
    void expensesDownComparedWithPreviousMonth() {
        MonthFigures prev = month("February 2026", "55000.00", "35000.00", cat(6, "Food", "5000.00"));
        MonthFigures cur = month("March 2026", "52000.00", "31000.00", cat(6, "Food", "5000.00"));
        Insight cmp = find(InsightGenerator.generate(cur, prev, null), "EXPENSE_VS_PREVIOUS_MONTH").orElseThrow();

        assertThat(cmp.values().get("direction")).isEqualTo("DOWN");
        assertThat((BigDecimal) cmp.values().get("change")).isEqualByComparingTo("-4000.00");
        assertThat((BigDecimal) cmp.values().get("percent")).isEqualByComparingTo("11.43");
    }

    @Test
    void previousExpenseOfZeroHasNoPercentage() {
        MonthFigures prev = month("January 2026", "0.00", "0.00");
        MonthFigures cur = month("February 2026", "1000.00", "400.00", cat(6, "Food", "400.00"));
        Insight cmp = find(InsightGenerator.generate(cur, prev, null), "EXPENSE_VS_PREVIOUS_MONTH").orElseThrow();

        assertThat(cmp.values().get("direction")).isEqualTo("UP");
        assertThat(cmp.values()).doesNotContainKey("percent");
        assertThat(cmp.message()).doesNotContain("%");
    }

    @Test
    void sameExpensesAsPreviousMonth() {
        MonthFigures prev = month("January 2026", "1000.00", "400.00", cat(6, "Food", "400.00"));
        MonthFigures cur = month("February 2026", "1000.00", "400.00", cat(6, "Food", "400.00"));
        Insight cmp = find(InsightGenerator.generate(cur, prev, null), "EXPENSE_VS_PREVIOUS_MONTH").orElseThrow();
        assertThat(cmp.values().get("direction")).isEqualTo("SAME");
    }

    @Test
    void topCategoryUpEighteenPercent() {
        MonthFigures prev = month("January 2026", "20000.00", "8000.00",
                cat(6, "Food", "5000.00"), cat(9, "Rent", "3000.00"));
        MonthFigures cur = month("February 2026", "20000.00", "8900.00",
                cat(6, "Food", "5900.00"), cat(9, "Rent", "3000.00"));
        Insight change = find(InsightGenerator.generate(cur, prev, null), "TOP_CATEGORY_CHANGE").orElseThrow();

        assertThat(change.values().get("category")).isEqualTo("Food");
        assertThat(change.values().get("direction")).isEqualTo("UP");
        assertThat((BigDecimal) change.values().get("percent")).isEqualByComparingTo("18.00");
        assertThat(change.message()).contains("up 18.00%");
    }

    @Test
    void topCategoryWithNoSpendingLastMonthIsSkipped() {
        MonthFigures prev = month("January 2026", "20000.00", "3000.00", cat(9, "Rent", "3000.00"));
        MonthFigures cur = month("February 2026", "20000.00", "8900.00",
                cat(6, "Food", "5900.00"), cat(9, "Rent", "3000.00"));
        assertThat(find(InsightGenerator.generate(cur, prev, null), "TOP_CATEGORY_CHANGE")).isEmpty();
    }

    @Test
    void averageExpenseIsOnlyShownWhenGiven() {
        MonthFigures m = month("January 2026", "50000.00", "32000.00", cat(6, "Food", "5030.00"));
        assertThat(find(InsightGenerator.generate(m, null, null), "AVERAGE_MONTHLY_EXPENSE")).isEmpty();

        Insight avg = find(InsightGenerator.generate(m, null, bd("32666.67")), "AVERAGE_MONTHLY_EXPENSE")
                .orElseThrow();
        assertThat((BigDecimal) avg.values().get("averageMonthlyExpense")).isEqualByComparingTo("32666.67");
    }

    @Test
    void suggestionsAreEmptyInVersionOne() {
        MonthFigures m = month("January 2026", "50000.00", "32000.00", cat(6, "Food", "5030.00"));
        assertThat(InsightGenerator.generate(m, null, null).suggestions()).isEmpty();
    }

    @Test
    void sameInputGivesSameOutput() {
        MonthFigures prev = month("January 2026", "50000.00", "32000.00", cat(6, "Food", "5000.00"));
        MonthFigures cur = month("February 2026", "55000.00", "35000.00", cat(6, "Food", "5900.00"));
        assertThat(InsightGenerator.generate(cur, prev, bd("33500.00")))
                .isEqualTo(InsightGenerator.generate(cur, prev, bd("33500.00")));
    }

    @Test
    void currentMonthIsRequired() {
        assertThatThrownBy(() -> InsightGenerator.generate(null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}