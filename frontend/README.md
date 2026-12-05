# Smart Finance Management System, Frontend

## What It Is

This is the React frontend application for the Smart Finance Management System Spring Boot API. Users can register an account, log in, add and manage financial transactions, or upload bank statements. The application also displays dashboard summaries and monthly financial analysis supplied by the backend.

## Tech Stack

- **React** (`^19.3.1`)
- **Vite** (`^8.3.6`)
- **Axios** (`^1.21.1`)
- **React Router** (`react-router-dom` `^7.18.7`)
- **Bootstrap 5** (`^5.3.9`, CSS only)

## Requirements

- Node.js
- A running Spring Boot backend on `http://localhost:8080`

## Setup (Windows Command Prompt)

```cmd
cd frontend
npm install
npm run dev
```

The Vite development server must run on port `5173` (`http://localhost:5173`) because the backend CORS configuration only allows that origin.

## Environment Variable

Configured in `.env.development`:

```env
VITE_API_BASE_URL=http://localhost:8080
```

## Scripts

Scripts defined in `package.json`:

| Script | Command | Description |
| --- | --- | --- |
| `dev` | `vite` | Starts the Vite development server |
| `build` | `vite build` | Builds the application for production |
| `lint` | `eslint .` | Runs ESLint across the project |
| `preview` | `vite preview` | Previews the production build locally |

## Folder Structure

Inside `src/`:

- `api/` — Axios client setup and endpoint modules for categories, finance, settings, statements, and transactions.
- `auth/` — Authentication context, provider, and hook for managing user session state.
- `components/` — Shared UI and routing components such as layout, protected route guard, modals, dialogs, alerts, and spinners.
- `pages/` — Route-level page components for authentication, dashboard, transactions, statement uploads, monthly analysis, and settings.
- `utils/` — Shared helper utilities for formatting, error handling, storage access, and debouncing.

## Pages and Routes

Routes defined in `src/App.jsx`:

| Path | Component / Element | Access | Notes |
| --- | --- | --- | --- |
| `/` | `Navigate` to `/dashboard` | Public | Redirects to `/dashboard` (`replace`) |
| `/login` | `Login` | Public | User login page |
| `/register` | `Register` | Public | User registration page |
| `/dashboard` | `Dashboard` | Protected (`Layout`) | Main financial dashboard |
| `/transactions` | `Transactions` | Protected (`Layout`) | All transactions view |
| `/income` | `Transactions` (`fixedType="CREDIT"`) | Protected (`Layout`) | Income transactions filtered to `CREDIT` |
| `/expenses` | `Transactions` (`fixedType="DEBIT"`) | Protected (`Layout`) | Expense transactions filtered to `DEBIT` |
| `/transactions/new` | `TransactionForm` (`key="new"`) | Protected (`Layout`) | Create a new transaction |
| `/transactions/:id/edit` | `TransactionForm` (`key="edit"`) | Protected (`Layout`) | Edit an existing transaction |
| `/statements` | `StatementUpload` | Protected (`Layout`) | Statement upload page |
| `/upload` | `UploadStatement` | Protected (`Layout`) | Alternate statement upload page |
| `/analysis` | `MonthlyAnalysis` (also `Analysis` / `MonthlyAnalysis` entries in `App.jsx`) | Protected (`Layout`) | Monthly financial analysis view |
| `/settings` | `Settings` | Protected (`Layout`) | Application/user settings |
| `*` | `NotFound` | Public | Fallback 404 page |

## Design Rules

- **No money arithmetic in the browser**: The backend API supplies all totals and calculated amounts.
- **Null balance display**: When balance is `null`, the UI displays `"Not available"`.
- **Token storage**: Authentication tokens are stored in `sessionStorage`.
- **Unauthorized handling**: An HTTP `401` response sends the user back to the login page.

## Known Limitations

- Token expiry is detected only when the API returns HTTP `401`.
- No automated frontend tests yet.
