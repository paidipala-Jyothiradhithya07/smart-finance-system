import { test, expect } from '@playwright/test';
import { createUser, importThreeMonths, loginAndWait } from './helpers';

test('the list shows 37 imported rows and the search narrows it', async ({ page, request }) => {
  const email = await createUser(request);
  await loginAndWait(page, email);
  await importThreeMonths(page);

  await page.goto('/transactions');
  await expect(page.getByTestId('transactions-summary')).toContainText('of 37');

  await page.getByTestId('transactions-search').fill('swiggy');
  await expect(page.getByTestId('transactions-summary')).not.toContainText('of 37');
  await expect(page.locator('[data-testid^="transaction-row-"]').first()).toContainText(/swiggy/i);
});

test('add a manual expense, then delete it', async ({ page, request }) => {
  const email = await createUser(request);
  await loginAndWait(page, email);

  await page.goto('/transactions/new');
  await page.getByTestId('tx-category').selectOption({ label: 'Food' });
  await page.getByTestId('tx-amount').fill('100');
  await page.getByTestId('tx-description').fill('E2E coffee');
  await page.getByTestId('tx-submit').click();

  await expect(page).toHaveURL(/\/transactions$/);
  const row = page.getByRole('row').filter({ hasText: 'E2E coffee' });
  await expect(row).toHaveCount(1);
  await expect(row).toContainText('$100.00');

  await row.getByRole('button', { name: 'Delete' }).click();
  await page.getByTestId('confirm-dialog').getByRole('button', { name: 'Delete' }).click();
  await expect(page.getByRole('row').filter({ hasText: 'E2E coffee' })).toHaveCount(0);
});

test('an invalid amount is rejected in the form', async ({ page, request }) => {
  const email = await createUser(request);
  await loginAndWait(page, email);

  await page.goto('/transactions/new');
  await page.getByTestId('tx-category').selectOption({ label: 'Food' });
  await page.getByTestId('tx-amount').fill('10.123');
  await page.getByTestId('tx-description').fill('bad amount');
  await page.getByTestId('tx-submit').click();

  await expect(page.getByText('Use digits with up to 2 decimals')).toBeVisible();
  await expect(page).toHaveURL(/\/transactions\/new/);
});

test('another user sees none of the first user data', async ({ browser, request }) => {
  const emailA = await createUser(request);
  const contextA = await browser.newContext();
  const pageA = await contextA.newPage();
  await loginAndWait(pageA, emailA);
  await importThreeMonths(pageA);
  await contextA.close();

  const emailB = await createUser(request);
  const contextB = await browser.newContext();
  const pageB = await contextB.newPage();
  await loginAndWait(pageB, emailB);

  await pageB.goto('/transactions');
  await expect(pageB.getByText('No transactions yet')).toBeVisible();
  await pageB.goto('/analysis');
  await expect(pageB.getByTestId('month-card-2026-01')).toHaveCount(0);
  await contextB.close();
});