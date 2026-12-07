package com.smartfinance.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class BudgetCalculatorTest {

    private static final BigDecimal EIGHTY = new BigDecimal("80");

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    @Test
    void exampleFromTheBrief() {
        BudgetProgressResult r = BudgetCalculator.calculate(bd("8000.00"), bd("6500.00"), EIGHTY);
        assertThat(r.remaining()).isEqualByComparingTo("1500.00");
        assertThat(r.percentUsed()).isEqualTo(bd("81.25"));
        assertThat(r.status()).isEqualTo(BudgetStatus.WARNING);
    }

    @Test
    void belowWarningIsOk() {
        BudgetProgressResult r = BudgetCalculator.calculate(bd("10000.00"), bd("7000.00"), EIGHTY);
        assertThat(r.percentUsed()).isEqualTo(bd("70.00"));
        assertThat(r.status()).isEqualTo(BudgetStatus.OK);
    }

    @Test
    void exactlyAtWarningIsWarning() {
        BudgetProgressResult r = BudgetCalculator.calculate(bd("10000.00"), bd("8000.00"), EIGHTY);
        assertThat(r.percentUsed()).isEqualTo(bd("80.00"));
        assertThat(r.status()).isEqualTo(BudgetStatus.WARNING);
    }

    @Test
    void exactlyAtBudgetIsWarningNotExceeded() {
        BudgetProgressResult r = BudgetCalculator.calculate(bd("10000.00"), bd("10000.00"), EIGHTY);
        assertThat(r.percentUsed()).isEqualTo(bd("100.00"));
        assertThat(r.remaining()).isEqualByComparingTo("0");
        assertThat(r.status()).isEqualTo(BudgetStatus.WARNING);
    }

    @Test
    void overBudgetIsExceededAndRemainingIsNegative() {
        BudgetProgressResult r = BudgetCalculator.calculate(bd("5000.00"), bd("6500.00"), EIGHTY);
        assertThat(r.percentUsed()).isEqualTo(bd("130.00"));
        assertThat(r.remaining()).isEqualByComparingTo("-1500.00");
        assertThat(r.status()).isEqualTo(BudgetStatus.EXCEEDED);
    }

    @Test
    void justOverBudgetIsExceededEvenWhenPercentRoundsTo100() {
        BudgetProgressResult r = BudgetCalculator.calculate(bd("100000.00"), bd("100000.01"), EIGHTY);
        assertThat(r.percentUsed()).isEqualTo(bd("100.00"));
        assertThat(r.status()).isEqualTo(BudgetStatus.EXCEEDED);
    }

    @Test
    void nothingSpentIsOk() {
        BudgetProgressResult r = BudgetCalculator.calculate(bd("8000.00"), BigDecimal.ZERO, EIGHTY);
        assertThat(r.percentUsed()).isEqualTo(bd("0.00"));
        assertThat(r.remaining()).isEqualByComparingTo("8000.00");
        assertThat(r.status()).isEqualTo(BudgetStatus.OK);
    }

    @Test
    void percentIsRoundedHalfUpToTwoDecimals() {
        assertThat(BudgetCalculator.calculate(bd("3"), bd("1"), EIGHTY).percentUsed()).isEqualTo(bd("33.33"));
        assertThat(BudgetCalculator.calculate(bd("3"), bd("2"), EIGHTY).percentUsed()).isEqualTo(bd("66.67"));
        // 0.125 rounds up to 0.13
        assertThat(BudgetCalculator.calculate(bd("8"), bd("0.01"), EIGHTY).percentUsed()).isEqualTo(bd("0.13"));
    }

    @Test
    void warningPercentIsConfigurable() {
        BigDecimal ninety = new BigDecimal("90");
        assertThat(BudgetCalculator.calculate(bd("10000.00"), bd("8500.00"), ninety).status())
                .isEqualTo(BudgetStatus.OK);
        assertThat(BudgetCalculator.calculate(bd("10000.00"), bd("9000.00"), ninety).status())
                .isEqualTo(BudgetStatus.WARNING);
    }

    @Test
    void invalidInputIsRejected() {
        assertThatThrownBy(() -> BudgetCalculator.calculate(BigDecimal.ZERO, bd("1"), EIGHTY))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BudgetCalculator.calculate(bd("100"), bd("-1"), EIGHTY))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BudgetCalculator.calculate(null, bd("1"), EIGHTY))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
