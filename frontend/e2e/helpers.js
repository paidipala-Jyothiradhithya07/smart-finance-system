import path from 'node:path';
import { expect } from '@playwright/test';

export const API = 'http://localhost:8080';
export const PASSWORD = 'Passw0rdE2E';

export function sample(name) {
  return path.resolve('..', 'sample-data', name);
}

export function newEmail() {
  return `e2e-${Date.now()}-${Math.floor(Math.random() * 1000000)}@example.com`;
}

// Creates a throwaway user through the API (USD, so amounts show as $157,000.00)
export async function createUser(request, currency = 'USD') {
  const email = newEmail();
  const response = await request.post(`${API}/api/auth/register`, {
    data: { name: 'E2E User', email, password: PASSWORD, currency },
  });
  if (response.status() !== 201) {
    throw new Error(`Could not create the test user: HTTP ${response.status()}`);
  }
  return email;
}

export async function login(page, email, password = PASSWORD) {
  await page.goto('/login');
  await page.getByTestId('login-email').fill(email);
  await page.getByTestId('login-password').fill(password);
  await page.getByTestId('login-submit').click();
}

export async function loginAndWait(page, email) {
  await login(page, email);
  await expect(page).toHaveURL(/\/dashboard/);
}

export async function importThreeMonths(page) {
  await page.goto('/upload');
  await page.getByTestId('upload-file-input').setInputFiles([
    sample('statement-2026-01.csv'),
    sample('statement-2026-02.csv'),
    sample('statement-2026-03.csv'),
  ]);
  await page.getByTestId('upload-preview-button').click();
  await expect(page.getByTestId('upload-import-button')).toBeEnabled();
  await page.getByTestId('upload-import-button').click();
  await expect(page.getByTestId('import-message')).toContainText(/imported/i);
}