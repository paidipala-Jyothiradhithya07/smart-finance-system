import client from './client';

export async function getBudgets(year, month) {
  const response = await client.get('/api/budgets', { params: { year, month } });
  return response.data;
}

export async function createBudget(body) {
  const response = await client.post('/api/budgets', body);
  return response.data;
}

export async function updateBudget(id, amount) {
  const response = await client.put(`/api/budgets/${id}`, { amount });
  return response.data;
}

export async function deleteBudget(id) {
  await client.delete(`/api/budgets/${id}`);
}

export default {
  getBudgets,
  createBudget,
  updateBudget,
  deleteBudget,
};
