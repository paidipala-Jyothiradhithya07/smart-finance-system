import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import { getOverview, getMonthlySummary, getCategorySummary } from '../api/finance';
import { getTransactions } from '../api/transactions';
import { getInsights } from '../api/insights';
import { getErrorMessage, getFieldErrors } from '../utils/errors';
import { formatMoney, formatDate } from '../utils/format';
import Spinner from '../components/Spinner';
import ErrorAlert from '../components/ErrorAlert';
import EmptyState from '../components/EmptyState';
import IncomeExpenseChart from '../components/IncomeExpenseChart';
import SavingsTrendChart from '../components/SavingsTrendChart';
import ExpenseCategoryChart from '../components/ExpenseCategoryChart';
import BalanceTrendChart from '../components/BalanceTrendChart';
import InsightsPanel from '../components/InsightsPanel';

function isMissing(value) {
  return value === null || value === undefined;
}

export default function Dashboard() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const currency = user?.currency ?? 'INR';

  const [state, setState] = useState({ status: 'loading', data: null, error: null });

  useEffect(() => {
    let cancelled = false;
    Promise.all([getOverview(), getMonthlySummary(), getTransactions({ size: 5 }), getCategorySummary(), getInsights().catch(() => null)])
      .then(([overview, monthSummary, transactionsPage, categories, insights]) => {
        if (!cancelled) {
          setState({
            status: 'ready',
            data: { overview, monthSummary, transactionsPage, categories, insights },
            error: null,
          });
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setState({ status: 'error', data: null, error });
        }
      });

    return () => {
      cancelled = true;
    };
  }, []);

  if (state.status === 'loading') {
    return (
      <div className="container py-4">
        <h1 className="h3 fw-bold mb-4">Dashboard</h1>
        <Spinner />
      </div>
    );
  }

  if (state.status === 'error') {
    return (
      <div className="container py-4">
        <h1 className="h3 fw-bold mb-4">Dashboard</h1>
        <ErrorAlert
          message={getErrorMessage(state.error)}
          fieldErrors={getFieldErrors(state.error)}
        />
      </div>
    );
  }

  const overview = state.data?.overview;
  const months = state.data?.monthSummary?.months ?? [];
  const categories = state.data?.categories?.expenseCategories ?? [];
  const transactions = Array.isArray(state.data?.transactionsPage?.content)
    ? state.data.transactionsPage.content
    : [];

  if (months.length === 0 && transactions.length === 0) {
    return (
      <div className="container py-4">
        <h1 className="h3 fw-bold mb-4">Dashboard</h1>
        <div className="text-center">
          <EmptyState
            title="No data yet"
            description="Upload a bank statement or add a transaction to get started."
            actionLabel="Upload a statement"
            onAction={() => navigate('/upload')}
          />
          <button
            type="button"
            className="btn btn-outline-primary"
            onClick={() => navigate('/transactions/new')}
          >
            Add transaction
          </button>
        </div>
      </div>
    );
  }

  const lastMonth = months.length > 0 ? months[months.length - 1] : null;
  const incomeTitle = lastMonth ? `Income - ${lastMonth.label}` : 'Income';
  const expensesTitle = lastMonth ? `Expenses - ${lastMonth.label}` : 'Expenses';
  const savingsTitle = lastMonth ? `Savings - ${lastMonth.label}` : 'Savings';

  function renderSavingsValue() {
    if (!lastMonth || isMissing(lastMonth.savings)) {
      return <span className="text-muted">Not available</span>;
    }
    const formatted = formatMoney(lastMonth.savings, currency);
    if (lastMonth.savings > 0) {
      return <span className="text-success">+ {formatted} surplus</span>;
    }
    if (lastMonth.savings < 0) {
      return <span className="text-danger">{formatted} deficit</span>;
    }
    return <span>{formatted}</span>;
  }

  return (
    <div className="container py-4">
      <h1 className="h3 fw-bold mb-4">Dashboard</h1>

      <div className="row g-3 mb-4">
        <div className="col-12 col-sm-6 col-xl-3">
          <div className="card h-100 shadow-sm border-0" data-testid="dashboard-balance">
            <div className="card-body">
              <h2 className="h6 card-subtitle text-muted mb-2">Total balance</h2>
              <div className="fs-4 fw-bold">
                {isMissing(overview?.closingBalance) ? (
                  <span
                    className="text-muted"
                    title="The uploaded statements have no balance information"
                  >
                    Not available
                  </span>
                ) : (
                  formatMoney(overview.closingBalance, currency)
                )}
              </div>
              <p className="text-muted small mb-0 mt-2">
                Money in the account, from your bank statements
              </p>
            </div>
          </div>
        </div>

        <div className="col-12 col-sm-6 col-xl-3">
          <div className="card h-100 shadow-sm border-0" data-testid="dashboard-income">
            <div className="card-body">
              <h2 className="h6 card-subtitle text-muted mb-2">{incomeTitle}</h2>
              <div className="fs-4 fw-bold">
                {lastMonth && !isMissing(lastMonth.totalIncome) ? (
                  formatMoney(lastMonth.totalIncome, currency)
                ) : (
                  <span className="text-muted">Not available</span>
                )}
              </div>
            </div>
          </div>
        </div>

        <div className="col-12 col-sm-6 col-xl-3">
          <div className="card h-100 shadow-sm border-0" data-testid="dashboard-expenses">
            <div className="card-body">
              <h2 className="h6 card-subtitle text-muted mb-2">{expensesTitle}</h2>
              <div className="fs-4 fw-bold">
                {lastMonth && !isMissing(lastMonth.totalExpense) ? (
                  formatMoney(lastMonth.totalExpense, currency)
                ) : (
                  <span className="text-muted">Not available</span>
                )}
              </div>
            </div>
          </div>
        </div>

        <div className="col-12 col-sm-6 col-xl-3">
          <div className="card h-100 shadow-sm border-0" data-testid="dashboard-savings">
            <div className="card-body">
              <h2 className="h6 card-subtitle text-muted mb-2">{savingsTitle}</h2>
              <div className="fs-4 fw-bold">{renderSavingsValue()}</div>
              <p className="text-muted small mb-0 mt-2">Savings = income minus expenses</p>
            </div>
          </div>
        </div>
      </div>

      <section aria-label="Charts" className="mb-4">
        <div className="row g-3">
          <div className="col-12 col-xl-6">
            <IncomeExpenseChart months={months} currency={currency} />
          </div>
          <div className="col-12 col-xl-6">
            <SavingsTrendChart months={months} currency={currency} />
          </div>
          <div className="col-12 col-xl-6">
            <ExpenseCategoryChart categories={categories} currency={currency} />
          </div>
          <div className="col-12 col-xl-6">
            <BalanceTrendChart months={months} currency={currency} />
          </div>
        </div>
      </section>

      <section aria-label="Insights" className="mb-4">
        <InsightsPanel insights={state.data.insights ?? null} loading={false} error="" />
      </section>

      <div className="mt-4">
        <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
          <h2 className="h5 mb-0 fw-bold">Recent transactions</h2>
          <div className="d-flex flex-wrap gap-2">
            <Link to="/transactions" className="btn btn-sm btn-outline-primary">
              View all transactions
            </Link>
            <Link to="/analysis" className="btn btn-sm btn-outline-secondary">
              Monthly analysis
            </Link>
          </div>
        </div>

        {transactions.length === 0 ? (
          <p className="text-muted">No recent transactions.</p>
        ) : (
          <div className="card shadow-sm border-0">
            <div className="table-responsive">
              <table className="table table-hover align-middle mb-0" data-testid="transactions-table">
                <thead className="table-light">
                  <tr>
                    <th scope="col">Date</th>
                    <th scope="col">Description</th>
                    <th scope="col">Category</th>
                    <th scope="col">Type</th>
                    <th scope="col" className="text-end">Amount</th>
                    <th scope="col">Source</th>
                  </tr>
                </thead>
                <tbody>
                  {transactions.map((tx) => {
                    const isCredit = tx.type === 'CREDIT';
                    return (
                      <tr key={tx.id} data-testid={`transaction-row-${tx.id}`}>
                        <td className="text-nowrap">{formatDate(tx.transactionDate)}</td>
                        <td>{tx.description}</td>
                        <td>{tx.categoryName || '-'}</td>
                        <td>
                          <span className={`badge ${isCredit ? 'bg-success' : 'bg-danger'}`}>
                            {isCredit ? '+ Credit' : '- Debit'}
                          </span>
                        </td>
                        <td className="text-end text-nowrap">
                          {formatMoney(tx.amount, currency)}
                        </td>
                        <td>
                          <span className="badge bg-light text-dark border">
                            {tx.source === 'BANK_STATEMENT' ? 'Bank' : 'Manual'}
                          </span>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
