package com.smartfinance.service;

import com.smartfinance.dto.request.BudgetAmountRequestDTO;
import com.smartfinance.dto.request.BudgetRequestDTO;
import com.smartfinance.dto.response.BudgetListResponseDTO;
import com.smartfinance.dto.response.BudgetResponseDTO;

public interface BudgetService {

    // year and month are optional: the current month is used when missing
    BudgetListResponseDTO list(Long userId, Integer year, Integer month);

    BudgetResponseDTO create(Long userId, BudgetRequestDTO request);

    BudgetResponseDTO updateAmount(Long userId, Long id, BudgetAmountRequestDTO request);

    void delete(Long userId, Long id);
}