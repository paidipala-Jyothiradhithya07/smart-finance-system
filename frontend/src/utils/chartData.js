export function toChartRows(months) {
  if (!Array.isArray(months)) {
    return [];
  }

  return months.map((month) => ({
    key: `${month.year}-${String(month.month).padStart(2, '0')}`,
    label: month.label,
    income: month.totalIncome,
    expense: month.totalExpense,
    savings: month.savings,
    closingBalance: month.closingBalance ?? null,
  }));
}

export function compactNumber(value) {
  if (value === null || value === undefined) {
    return '';
  }

  return new Intl.NumberFormat('en', {
    notation: 'compact',
    maximumFractionDigits: 1,
  }).format(value);
}
