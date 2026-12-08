import client from './client';

export async function getInsights(year, month) {
  const params = {};
  if (year !== undefined && year !== null && year !== '') {
    params.year = year;
  }
  if (month !== undefined && month !== null && month !== '') {
    params.month = month;
  }

  const response = await client.get('/api/finance/insights', { params });
  return response.data;
}

export default {
  getInsights,
};
