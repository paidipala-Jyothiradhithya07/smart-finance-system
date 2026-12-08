package com.smartfinance.analysis;

import java.util.List;

public record InsightResult(List<Insight> facts, List<Insight> suggestions) {
}