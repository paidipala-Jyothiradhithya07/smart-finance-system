import { apiClient } from './client';

// Only send from/to when they have a value (an empty string would be sent as "from=")
function rangeParams(from, to) {
  const params = {};
  if (from) {
    params.from = from;
  }
  if (to) {
    params.to = to;
  }
  return params;
}

export const financeApi = {
  overview(from, to) {
    return apiClient.get('/api/finance/overview', {
      params: rangeParams(from, to),
    });
  },

  monthlySummary(from, to) {
    return apiClient.get('/api/finance/monthly-summary', {
      params: rangeParams(from, to),
    });
  },

  categorySummary(from, to) {
    return apiClient.get('/api/finance/category-summary', {
      params: rangeParams(from, to),
    });
  },

  // For Dashboard: get overview and monthly summary
  getOverview(from, to) {
    return financeApi.overview(from, to);
  },

  getMonthlySummary(from, to) {
    return financeApi.monthlySummary(from, to);
  },

  // Overview and monthly summary with no date range (all data)
  getDefaultOverview() {
    return financeApi.overview();
  },

  getDefaultMonthlySummary() {
    return financeApi.monthlySummary();
  },
};

export default financeApi;