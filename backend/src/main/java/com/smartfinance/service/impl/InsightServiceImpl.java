package com.smartfinance.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartfinance.analysis.CategoryAmount;
import com.smartfinance.analysis.InsightGenerator;
import com.smartfinance.analysis.InsightResult;
import com.smartfinance.analysis.MonthFigures;
import com.smartfinance.dto.response.InsightsResponseDTO;
import com.smartfinance.entity.enums.TransactionType;
import com.smartfinance.exception.InvalidRequestException;
import com.smartfinance.repository.TransactionRepository;
import com.smartfinance.service.InsightService;

@Service
public class InsightServiceImpl implements InsightService {

    private final TransactionRepository transactionRepository;

    public InsightServiceImpl(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    // Sums for one month, added up from the database rows
    private static final class Totals {
        private BigDecimal income = BigDecimal.ZERO.setScale(2);
        private BigDecimal expense = BigDecimal.ZERO.setScale(2);
        private long count;
    }

    @Override
    @Transactional(readOnly = true)
    public InsightsResponseDTO insights(Long userId, Integer year, Integer month) {
        if ((year == null) != (month == null)) {
            throw new InvalidRequestException("Give both year and month, or neither");
        }
        if (year != null && (year < 2000 || year > 2100)) {
            throw new InvalidRequestException("Year must be between 2000 and 2100");
        }
        if (month != null && (month < 1 || month > 12)) {
            throw new InvalidRequestException("Month must be between 1 and 12");
        }

        Optional<LocalDate> earliest = transactionRepository.findEarliestTransactionDate(userId);
        Optional<LocalDate> latest = transactionRepository.findLatestTransactionDate(userId);
        if (earliest.isEmpty() || latest.isEmpty()) {
            return empty(null);
        }

        YearMonth selected = year != null ? YearMonth.of(year, month) : YearMonth.from(latest.get());
        YearMonth first = YearMonth.from(earliest.get());
        if (selected.isBefore(first)) {
            return empty(selected);
        }

        // One query for every month from the first month with data up to the selected month
        Map<YearMonth, Totals> totals = new HashMap<>();
        for (Object[] row : transactionRepository.sumByMonthAndType(
                userId, first.atDay(1), selected.atEndOfMonth())) {
            YearMonth ym = YearMonth.of(((Number) row[0]).intValue(), ((Number) row[1]).intValue());
            Totals t = totals.computeIfAbsent(ym, k -> new Totals());
            BigDecimal sum = toBigDecimal(row[3]);
            if (toType(row[2]) == TransactionType.DEBIT) {
                t.expense = t.expense.add(sum);
            } else {
                t.income = t.income.add(sum);
            }
            t.count += ((Number) row[4]).longValue();
        }

        Totals current = totals.get(selected);
        if (current == null || current.count == 0) {
            return empty(selected);
        }

        // Previous month: only when it really has transactions, otherwise every comparison is skipped
        MonthFigures previousFigures = null;
        YearMonth previousMonth = selected.minusMonths(1);
        Totals previous = totals.get(previousMonth);
        if (previous != null && previous.count > 0) {
            previousFigures = figures(userId, previousMonth, previous);
        }

        // Average expense per month from the first month with data to the selected month.
        // Empty months count, the same way the overview divides.
        BigDecimal expenseSum = BigDecimal.ZERO.setScale(2);
        for (Totals t : totals.values()) {
            expenseSum = expenseSum.add(t.expense);
        }
        long months = ChronoUnit.MONTHS.between(first, selected) + 1;
        BigDecimal average = expenseSum.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);

        InsightResult result = InsightGenerator.generate(
                figures(userId, selected, current), previousFigures, average);

        return new InsightsResponseDTO(selected.getYear(), selected.getMonthValue(), label(selected),
                result.facts(), result.suggestions());
    }

    private MonthFigures figures(Long userId, YearMonth ym, Totals t) {
        return new MonthFigures(ym.getYear(), ym.getMonthValue(), label(ym),
                t.income, t.expense, t.income.subtract(t.expense), expenseCategories(userId, ym));
    }

    // This month's DEBIT categories, summed by the database
    private List<CategoryAmount> expenseCategories(Long userId, YearMonth ym) {
        List<CategoryAmount> list = new ArrayList<>();
        for (Object[] row : transactionRepository.sumByCategoryAndType(
                userId, ym.atDay(1), ym.atEndOfMonth())) {
            if (toType(row[2]) == TransactionType.DEBIT) {
                list.add(new CategoryAmount(((Number) row[0]).longValue(), (String) row[1],
                        toBigDecimal(row[3])));
            }
        }
        return list;
    }

    // Same helpers as FinanceServiceImpl: the value may arrive as an enum or as text
    private static BigDecimal toBigDecimal(Object value) {
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(String.valueOf(value));
    }

    private static TransactionType toType(Object value) {
        return value instanceof TransactionType type ? type : TransactionType.valueOf(String.valueOf(value));
    }

    private static String label(YearMonth ym) {
        return ym.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + ym.getYear();
    }

    private static InsightsResponseDTO empty(YearMonth ym) {
        return new InsightsResponseDTO(
                ym == null ? null : ym.getYear(),
                ym == null ? null : ym.getMonthValue(),
                ym == null ? null : label(ym),
                List.of(), List.of());
    }
}