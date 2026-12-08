package com.smartfinance.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartfinance.dto.response.InsightsResponseDTO;
import com.smartfinance.security.AuthenticatedUser;
import com.smartfinance.service.InsightService;

@RestController
@RequestMapping("/api/finance/insights")
public class InsightController {

    private final InsightService insightService;

    public InsightController(InsightService insightService) {
        this.insightService = insightService;
    }

    @GetMapping
    public InsightsResponseDTO insights(@AuthenticationPrincipal AuthenticatedUser principal,
                                        @RequestParam(required = false) Integer year,
                                        @RequestParam(required = false) Integer month) {
        return insightService.insights(principal.getId(), year, month);
    }
}