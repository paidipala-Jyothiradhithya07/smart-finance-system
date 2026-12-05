import client from './client';

export async function getMonthlySummary(params) {
  const response = await client.get('/api/finance/monthly-summary', { params });
  return response.data;
}

export async function getOverview(params) {
  const response = await client.get('/api/finance/overview', { params });
  return response.data;
}

export async function getCategorySummary(params) {
  const response = await client.get('/api/finance/category-summary', { params });
  return response.data;
}

// The newest transactions, for the dashboard (a page object: { content, ... })
export async function getRecentTransactions(size = 5) {
  const response = await client.get('/api/transactions', {
    params: { page: 0, size, sortBy: 'transactionDate', direction: 'desc' },
  });
  return response.data;
}

const finance = {
  getMonthlySummary,
  getOverview,
  getCategorySummary,
  getRecentTransactions,
};

export default finance;