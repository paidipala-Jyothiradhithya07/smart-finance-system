import client from './client';

export async function getCurrencies() {
  const response = await client.get('/api/meta/currencies');
  return response.data;
}

export async function updateProfile(name, currency) {
  const response = await client.put('/api/auth/me', { name, currency });
  return response.data;
}

export async function listCategories() {
  const response = await client.get('/api/categories');
  return response.data;
}

export async function createCategory(name, type) {
  const response = await client.post('/api/categories', { name, type });
  return response.data;
}

export async function updateCategory(id, name, type) {
  const response = await client.put(`/api/categories/${id}`, { name, type });
  return response.data;
}

export async function deleteCategory(id) {
  await client.delete(`/api/categories/${id}`);
}
