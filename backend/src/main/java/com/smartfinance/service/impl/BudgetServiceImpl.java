package com.smartfinance.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartfinance.analysis.BudgetCalculator;
import com.smartfinance.analysis.BudgetProgressResult;
import com.smartfinance.analysis.BudgetStatus;
import com.smartfinance.dto.request.BudgetAmountRequestDTO;
import com.smartfinance.dto.request.BudgetRequestDTO;
import com.smartfinance.dto.response.BudgetListResponseDTO;
import com.smartfinance.dto.response.BudgetResponseDTO;
import com.smartfinance.entity.Budget;
import com.smartfinance.entity.Category;
import com.smartfinance.entity.enums.CategoryType;
import com.smartfinance.entity.enums.TransactionType;
import com.smartfinance.exception.ConflictException;
import com.smartfinance.exception.InvalidRequestException;
import com.smartfinance.exception.ResourceNotFoundException;
import com.smartfinance.mapper.BudgetMapper;
import com.smartfinance.repository.BudgetRepository;
import com.smartfinance.repository.CategoryRepository;
import com.smartfinance.repository.TransactionRepository;
import com.smartfinance.repository.UserRepository;
import com.smartfinance.service.BudgetService;

@Service
public class BudgetServiceImpl implements BudgetService {

    private static final Logger log = LoggerFactory.getLogger(BudgetServiceImpl.class);

    private final BudgetRepository budgetRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final BigDecimal warningPercent;

    public BudgetServiceImpl(BudgetRepository budgetRepository,
                             CategoryRepository categoryRepository,
                             TransactionRepository transactionRepository,
                             UserRepository userRepository,
                             Clock clock,
                             @Value("${app.budget.warning-percent:80}") BigDecimal warningPercent) {
        this.budgetRepository = budgetRepository;
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
        this.clock = clock;
        this.warningPercent = warningPercent;
    }

    @Override
    @Transactional(readOnly = true)
    public BudgetListResponseDTO list(Long userId, Integer year, Integer month) {
        LocalDate today = LocalDate.now(clock);
        int y = year != null ? year : today.getYear();
        int m = month != null ? month : today.getMonthValue();
        validatePeriod(y, m);

        Map<Long, BigDecimal> spentByCategory = spentByCategory(userId, y, m);

        List<BudgetResponseDTO> items = budgetRepository
                .findByUserIdAndBudgetYearAndBudgetMonth(userId, y, m).stream()
                .map(b -> toResponse(b, spentByCategory))
                .sorted(Comparator.comparing(BudgetResponseDTO::categoryName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        BigDecimal totalBudget = BigDecimal.ZERO.setScale(2);
        BigDecimal totalSpent = BigDecimal.ZERO.setScale(2);
        for (BudgetResponseDTO item : items) {
            totalBudget = totalBudget.add(item.budget());
            totalSpent = totalSpent.add(item.spent());
        }
        BigDecimal totalRemaining = totalBudget.subtract(totalSpent);

        BigDecimal overallPercent = BigDecimal.ZERO.setScale(2);
        BudgetStatus overallStatus = null;
        if (totalBudget.signum() > 0) {
            BudgetProgressResult overall = BudgetCalculator.calculate(totalBudget, totalSpent, warningPercent);
            overallPercent = overall.percentUsed();
            overallStatus = overall.status();
        }

        return new BudgetListResponseDTO(y, m, items, totalBudget, totalSpent, totalRemaining,
                overallPercent, overallStatus);
    }

    @Override
    @Transactional
    public BudgetResponseDTO create(Long userId, BudgetRequestDTO request) {
        int y = request.budgetYear();
        int m = request.budgetMonth();
        validatePeriod(y, m);

        // Someone else's category is reported as "not found"
        Category category = categoryRepository.findAccessibleById(request.categoryId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        if (category.getType() == CategoryType.INCOME) {
            throw new InvalidRequestException("A budget needs an expense category");
        }
        if (budgetRepository.existsByUserIdAndCategoryIdAndBudgetYearAndBudgetMonth(
                userId, category.getId(), y, m)) {
            throw new ConflictException("A budget for this category and month already exists");
        }

        Budget budget = new Budget();
        budget.setUser(userRepository.getReferenceById(userId));
        budget.setCategory(category);
        budget.setBudgetYear(y);
        budget.setBudgetMonth(m);
        budget.setAmount(request.amount());

        try {
            budget = budgetRepository.saveAndFlush(budget);
        } catch (DataIntegrityViolationException ex) {
            // The database unique key is the final safety net if two requests race
            throw new ConflictException("A budget for this category and month already exists");
        }
        log.info("User id={} created budget id={}", userId, budget.getId());
        return toResponse(budget, spentByCategory(userId, y, m));
    }

    @Override
    @Transactional
    public BudgetResponseDTO updateAmount(Long userId, Long id, BudgetAmountRequestDTO request) {
        Budget budget = budgetRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Budget not found"));
        budget.setAmount(request.amount());
        budget = budgetRepository.saveAndFlush(budget);
        return toResponse(budget, spentByCategory(userId, budget.getBudgetYear(), budget.getBudgetMonth()));
    }

    @Override
    @Transactional
    public void delete(Long userId, Long id) {
        Budget budget = budgetRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Budget not found"));
        budgetRepository.delete(budget);
        log.info("User id={} deleted budget id={}", userId, id);
    }

    private void validatePeriod(int year, int month) {
        if (year < 2000 || year > 2100) {
            throw new InvalidRequestException("Year must be between 2000 and 2100");
        }
        if (month < 1 || month > 12) {
            throw new InvalidRequestException("Month must be between 1 and 12");
        }
    }

    // Sum of this user's DEBIT amounts per category in one month, calculated by the database
    private Map<Long, BigDecimal> spentByCategory(Long userId, int year, int month) {
        YearMonth ym = YearMonth.of(year, month);
        List<Object[]> rows = transactionRepository.sumByCategoryAndType(
                userId, ym.atDay(1), ym.atEndOfMonth());
        Map<Long, BigDecimal> spent = new HashMap<>();
        for (Object[] row : rows) {
        	if (TransactionType.DEBIT.name().equals(String.valueOf(row[2])))  {
                BigDecimal sum = row[3] instanceof BigDecimal b ? b : new BigDecimal(row[3].toString());
                spent.put(((Number) row[0]).longValue(), sum);
            }
        }
        return spent;
    }

    private BudgetResponseDTO toResponse(Budget budget, Map<Long, BigDecimal> spentByCategory) {
        BigDecimal spent = spentByCategory
                .getOrDefault(budget.getCategory().getId(), BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BudgetProgressResult progress = BudgetCalculator.calculate(budget.getAmount(), spent, warningPercent);
        return BudgetMapper.toResponse(budget, progress);
    }
    private static BigDecimal toBigDecimal(Object value) {
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(String.valueOf(value));
    }

    private static TransactionType toType(Object value) {
        return value instanceof TransactionType type ? type : TransactionType.valueOf(String.valueOf(value));
    }
}