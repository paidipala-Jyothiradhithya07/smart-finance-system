package com.smartfinance.dto.response;

import java.util.List;

import com.smartfinance.analysis.Insight;

// year, month and label are null when the user has no data
public record InsightsResponseDTO(
        Integer year,
        Integer month,
        String label,
        List<Insight> facts,
        List<Insight> suggestions) {
}