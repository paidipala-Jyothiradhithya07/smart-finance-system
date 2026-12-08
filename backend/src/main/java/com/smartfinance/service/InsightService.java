package com.smartfinance.service;

import com.smartfinance.dto.response.InsightsResponseDTO;

public interface InsightService {

    // year and month are optional (give both or neither). Default: the latest month with data.
    InsightsResponseDTO insights(Long userId, Integer year, Integer month);
}