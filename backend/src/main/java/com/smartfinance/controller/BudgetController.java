package com.smartfinance.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.smartfinance.dto.request.BudgetAmountRequestDTO;
import com.smartfinance.dto.request.BudgetRequestDTO;
import com.smartfinance.dto.response.BudgetListResponseDTO;
import com.smartfinance.dto.response.BudgetResponseDTO;
import com.smartfinance.security.AuthenticatedUser;
import com.smartfinance.service.BudgetService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/budgets")
public class BudgetController {

    private final BudgetService budgetService;

    public BudgetController(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @GetMapping
    public BudgetListResponseDTO list(@AuthenticationPrincipal AuthenticatedUser principal,
                                      @RequestParam(required = false) Integer year,
                                      @RequestParam(required = false) Integer month) {
        return budgetService.list(principal.getId(), year, month);
    }

    @PostMapping
    public ResponseEntity<BudgetResponseDTO> create(@AuthenticationPrincipal AuthenticatedUser principal,
                                                    @Valid @RequestBody BudgetRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(budgetService.create(principal.getId(), request));
    }

    @PutMapping("/{id}")
    public BudgetResponseDTO update(@AuthenticationPrincipal AuthenticatedUser principal,
                                    @PathVariable Long id,
                                    @Valid @RequestBody BudgetAmountRequestDTO request) {
        return budgetService.updateAmount(principal.getId(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
        budgetService.delete(principal.getId(), id);
    }
}