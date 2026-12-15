# Smart Finance Management System

A full-stack web app for tracking personal finances. Users register, enter income and
expenses by hand, or upload 2-3 months of bank statements (CSV or Excel). The app
imports them with validation and duplicate detection, then shows income, expenses,
savings, opening and closing balances for each month, plus an overall summary.

## Features
- Registration and login with JWT authentication (BCrypt password hashing)
- Transactions: add, edit, delete, search, filter, paginate
- Bank statement import: header detection, row validation, duplicate detection
  (file hash + row fingerprint), preview before import, undo by deleting the statement
- Monthly analysis: income, expenses, savings, bank balances (shown separately)
- Charts, budgets with progress tracking, and calculated insights
- Currency symbol per user (INR, USD, GBP; amounts are not converted)

## Tech stack
Backend: Java 17, Spring Boot 4.1, Spring Security 7, Spring Data JPA, MySQL 8, Flyway,
Apache POI, Commons CSV, jjwt. Frontend: React (Vite), Axios, React Router, Bootstrap 5, Recharts.
Tests: JUnit 5, Mockito, AssertJ, MockMvc, Playwright.

## Design decisions
- Money is BigDecimal / DECIMAL(15,2); the frontend does no money arithmetic
- Savings is income minus expenses and is never confused with the bank balance
- A missing bank balance is shown as "Not available", never 0
- Every query is scoped to the logged-in user; another user's record returns 404
- Schema is managed only by Flyway; Hibernate runs with ddl-auto=validate

## Run locally
1. Create the MySQL schema `smart_finance` and a user `finance_user`.
2. Create `backend/src/main/resources/application-dev.yml` (not committed) with the
   datasource, `app.jwt.secret` (32+ chars).
3. Backend: run `SmartFinanceApplication` (port 8080).
4. Frontend: `cd frontend`, `npm install`, `npm run dev` (port 5173).
   Set `VITE_API_BASE_URL=http://localhost:8080` in `frontend/.env.development`.

## Tests
[Fill in the real numbers from your last full run.]

## Known limitations
No refresh tokens or token revocation, no login rate limiting, no PDF statements,
no Docker/CI yet.