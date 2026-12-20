import { test, expect } from '@playwright/test';
import { createUser, importThreeMonths, loginAndWait } from './helpers';

test('importing the three sample files shows the reference numbers', async ({ page, request }) => {
  const email = await createUser(request);
  await loginAndWait(page, email);
  await importThreeMonths(page);

  await page.goto('/analysis');

  // overview totals
  await expect(page.getByTestId('overview-total-income')).toContainText('$157,000.00');
  await expect(page.getByTestId('overview-total-expense')).toContainText('$98,000.00');
  await expect(page.getByTestId('overview-total-savings')).toContainText('$59,000.00');
  await expect(page.getByTestId('overview-savings-trend')).toContainText('Increasing');

  // one card per month, each equal to the reference table
  const january = page.getByTestId('month-card-2026-01');
  await expect(january).toContainText('$50,000.00');
  await expect(january).toContainText('$32,000.00');
  await expect(january).toContainText('$18,000.00');
  await expect(january).toContainText('$20,000.00');
  await expect(january).toContainText('$38,000.00');
  await expect(january).toContainText('13 transactions');

  const february = page.getByTestId('month-card-2026-02');
  await expect(february).toContainText('$55,000.00');
  await expect(february).toContainText('$35,000.00');
  await expect(february).toContainText('$58,000.00');

  const march = page.getByTestId('month-card-2026-03');
  await expect(march).toContainText('$52,000.00');
  await expect(march).toContainText('$31,000.00');
  await expect(march).toContainText('$21,000.00');
  await expect(march).toContainText('$79,000.00');
});

test('the dashboard shows the latest month', async ({ page, request }) => {
  const email = await createUser(request);
  await loginAndWait(page, email);
  await importThreeMonths(page);

  await page.goto('/dashboard');
  await expect(page.getByTestId('dashboard-income')).toContainText('$52,000.00');
  await expect(page.getByTestId('dashboard-expenses')).toContainText('$31,000.00');
  await expect(page.getByTestId('dashboard-savings')).toContainText('$21,000.00');
  await expect(page.getByTestId('dashboard-balance')).toContainText('$79,000.00');
});

test('importing the same files again adds nothing', async ({ page, request }) => {
  const email = await createUser(request);
  await loginAndWait(page, email);
  await importThreeMonths(page);

  await importThreeMonths(page);
  await expect(page.getByText('Already imported').first()).toBeVisible();

  await page.goto('/transactions');
  await expect(page.getByTestId('transactions-summary')).toContainText('of 37');
});

test('the analysis range narrows to the chosen months', async ({ page, request }) => {
  const email = await createUser(request);
  await loginAndWait(page, email);
  await importThreeMonths(page);

  await page.goto('/analysis?from=2026-02&to=2026-03');
  await expect(page.getByTestId('month-card-2026-02')).toBeVisible();
  await expect(page.getByTestId('month-card-2026-03')).toBeVisible();
  await expect(page.getByTestId('month-card-2026-01')).toHaveCount(0);
});