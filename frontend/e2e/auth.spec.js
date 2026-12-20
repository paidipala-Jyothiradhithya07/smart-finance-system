import { test, expect } from '@playwright/test';
import { PASSWORD, createUser, login, loginAndWait, newEmail } from './helpers';

test('register in the browser, log in, and log out', async ({ page }) => {
  const email = newEmail();

  await page.goto('/register');
  await page.locator('#register-name-input').fill('Browser User');
  await page.locator('#register-email-input').fill(email);
  await page.locator('#register-password-input').fill(PASSWORD);
  await page.locator('#register-currency-select').selectOption('USD');
  await page.getByTestId('register-submit').click();

  await expect(page).toHaveURL(/\/login/);
  await expect(page.getByText('Registration successful')).toBeVisible();

  await loginAndWait(page, email);
  await page.getByTestId('nav-logout').click();
  await expect(page).toHaveURL(/\/login/);
});

test('a wrong password shows an error and does not look like an expired session', async ({ page, request }) => {
  const email = await createUser(request);
  await login(page, email, 'WrongPass123');

  await expect(page.getByRole('alert')).toContainText('Invalid email or password');
  await expect(page).toHaveURL(/\/login/);
  await expect(page.getByText('Your session has expired')).toHaveCount(0);
});

test('a protected page sends a logged-out visitor to the login page', async ({ page }) => {
  await page.goto('/transactions');
  await expect(page).toHaveURL(/\/login/);
});

test('an expired session returns to login with a notice', async ({ page, request }) => {
  const email = await createUser(request);
  await loginAndWait(page, email);

  // delete the token, then use the app
  await page.evaluate(() => sessionStorage.clear());
  await page.getByRole('link', { name: 'Transactions', exact: true }).click();

  await expect(page).toHaveURL(/\/login/);
  await expect(page.getByText('Your session has expired')).toBeVisible();
});