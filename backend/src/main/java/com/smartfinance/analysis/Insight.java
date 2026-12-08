package com.smartfinance.analysis;

import java.util.Map;

/** code: stable identifier. message: plain English. values: raw numbers so the frontend can format money. */
public record Insight(String code, String message, Map<String, Object> values) {
}