import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { getCategorySummary, getMonthlySummary, getOverview } from '../api/finance';
import { getInsights } from '../api/insights';
import { getErrorMessage, getFieldErrors } from '../utils/errors';
import { formatMoney } from '../utils/format';
import Spinner from '../components/Spinner';
import ErrorAlert from '../components/ErrorAlert';
import EmptyState from '../components/EmptyState';
import IncomeExpenseChart from '../components/IncomeExpenseChart';
import SavingsTrendChart from '../components/SavingsTrendChart';
import ExpenseCategoryChart from '../components/ExpenseCategoryChart';
import SpendingTrendChart from '../components/SpendingTrendChart';
import BalanceTrendChart from '../components/BalanceTrendChart';
import InsightsPanel from '../components/InsightsPanel';

const MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/;

const SOURCE_TEXT = {
  STATEMENT: 'from the bank statement',
  CARRIED_FORWARD: 'carried forward from the previous month',
  CALCULATED: 'calculated: opening balance + income - expenses',
  UNAVAILABLE: 'not available: the statements have no balance information',
};

const TREND = {
  INCREASING: { label: 'Increasing', style: 'text-bg-success' },
  DECREASING: { label: 'Decreasing', style: 'text-bg-danger' },
  STABLE: { label: 'Stable', style: 'text-bg-secondary' },
  MIXED: { label: 'Mixed (up and down)', style: 'text-bg-warning' },
  INSUFFICIENT_DATA: { label: 'Not enough data (needs 2 months)', style: 'text-bg-secondary' },
};

// Formatting only, no arithmetic: shows the API's percentage with two decimals
const percentFormat = new Intl.NumberFormat('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

function pad(number) {
  return String(number).padStart(2, '0');
}

function monthKey(month) {
  return `${month.year}-${pad(month.month)}`;
}

// First and last day of a month, for the "View transactions" link (date logic, not money)
function monthDates(month) {
  const lastDay = new Date(month.year, month.month, 0).getDate();
  return { from: `${monthKey(month)}-01`, to: `${monthKey(month)}-${pad(lastDay)}` };
}

function isMissing(value) {
  return value === null || value === undefined;
}

// ---------- small display pieces ----------

function SignedMoney({ value, currency, testId }) {
  if (isMissing(value)) {
    return <span className="text-muted">Not available</span>;
  }
  const tone = value > 0 ? 'text-success' : value < 0 ? 'text-danger' : 'text-body';
  return (
    <span className={tone} data-testid={testId}>
      {value > 0 ? '+ ' : ''}
      {formatMoney(value, currency)}
    </span>
  );
}

function savingsWord(value) {
  if (value > 0) {
    return 'surplus';
  }
  return value < 0 ? 'deficit' : 'break-even';
}

function BalanceLine({ label, value, source, currency }) {
  return (
    <div className="mb-2">
      <div className="d-flex justify-content-between">
        <span className="text-muted">{label}</span>
        {isMissing(value) ? (
          <span className="text-muted" title="The uploaded statements have no balance information for this period">
            Not available
          </span>
        ) : (
          <span>{formatMoney(value, currency)}</span>
        )}
      </div>
      <div className="small text-muted">{SOURCE_TEXT[source] ?? source}</div>
    </div>
  );
}

function Stat({ label, testId, children }) {
  return (
    <div className="col-6 col-md-4 col-lg-3">
      <div className="border rounded p-2 h-100">
        <div className="small text-muted">{label}</div>
        <div className="fw-semibold" data-testid={testId}>{children}</div>
      </div>
    </div>
  );
}

function amountOf(highest, currency) {
  if (!highest) {
    return 'None';
  }
  return `${highest.label}: ${formatMoney(highest.amount, currency)}`;
}

// ---------- overview ----------

function OverviewPanel({ overview, currency }) {
  const trend = TREND[overview.savingsTrend] ?? { label: overview.savingsTrend, style: 'text-bg-secondary' };
  const changes = overview.savingsChanges ?? [];

  return (
    <section aria-label="Overview" className="card card-body mb-4">
      <h2 className="h5">Overview</h2>
      <p className="text-muted small">
        {overview.monthsInRange} month(s) in this range, {overview.monthsWithTransactions} with transactions,{' '}
        {overview.transactionCount} transactions in total.
      </p>

      <div className="row g-2 mb-3">
        <Stat label="Total income" testId="overview-total-income">
          {formatMoney(overview.totalIncome, currency)}
        </Stat>
        <Stat label="Total expenses" testId="overview-total-expense">
          {formatMoney(overview.totalExpense, currency)}
        </Stat>
        <Stat label="Total savings (income minus expenses)" testId="overview-total-savings">
          <SignedMoney value={overview.totalSavings} currency={currency} />
        </Stat>
        <Stat label="Savings trend" testId="overview-savings-trend">
          <span className={`badge ${trend.style}`}>{trend.label}</span>
        </Stat>
        <Stat label="Average monthly income" testId="overview-average-income">
          {formatMoney(overview.averageMonthlyIncome, currency)}
        </Stat>
        <Stat label="Average monthly expenses" testId="overview-average-expense">
          {formatMoney(overview.averageMonthlyExpense, currency)}
        </Stat>
        <Stat label="Average monthly savings" testId="overview-average-savings">
          <SignedMoney value={overview.averageMonthlySavings} currency={currency} />
        </Stat>
        <Stat label="Highest spending month" testId="overview-highest-spending">
          {amountOf(overview.highestSpendingMonth, currency)}
        </Stat>
        <Stat label="Highest income month" testId="overview-highest-income">
          {amountOf(overview.highestIncomeMonth, currency)}
        </Stat>
        <Stat label="Account balance at the start of the range" testId="overview-opening-balance">
          {isMissing(overview.openingBalance) ? 'Not available' : formatMoney(overview.openingBalance, currency)}
        </Stat>
        <Stat label="Account balance at the end of the range" testId="overview-closing-balance">
          {isMissing(overview.closingBalance) ? 'Not available' : formatMoney(overview.closingBalance, currency)}
        </Stat>
      </div>

      {changes.length > 0 && (
        <>
          <h3 className="h6">Savings, month by month</h3>
          <div className="table-responsive">
            <table className="table table-sm mb-0" data-testid="savings-changes">
              <thead>
                <tr>
                  <th scope="col">Month</th>
                  <th scope="col" className="text-end">Savings</th>
                  <th scope="col" className="text-end">Change from previous month</th>
                  <th scope="col" className="text-end">Change %</th>
                </tr>
              </thead>
              <tbody>
                {changes.map((change) => (
                  <tr key={change.month}>
                    <td>{change.label}</td>
                    <td className="text-end"><SignedMoney value={change.savings} currency={currency} /></td>
                    <td className="text-end">
                      {isMissing(change.changeFromPrevious) ? (
                        '-'
                      ) : (
                        <SignedMoney value={change.changeFromPrevious} currency={currency} />
                      )}
                    </td>
                    <td className="text-end">
                      {isMissing(change.changePercent)
                        ? '-'
                        : `${change.changePercent > 0 ? '+' : ''}${percentFormat.format(change.changePercent)}%`}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </section>
  );
}

// ---------- months ----------

function MonthCard({ month, currency }) {
  const dates = monthDates(month);
  const query = new URLSearchParams({ from: dates.from, to: dates.to }).toString();
  const count = month.transactionCount;

  return (
    <div className="col-12 col-md-6 col-xl-4">
      <article className="card h-100" data-testid={`month-card-${monthKey(month)}`}>
        <div className="card-header d-flex justify-content-between align-items-center">
          <h3 className="h6 mb-0">{month.label}</h3>
          <span className="badge text-bg-light border">
            {count} transaction{count === 1 ? '' : 's'}
          </span>
        </div>
        <div className="card-body">
          <div className="d-flex justify-content-between">
            <span className="text-muted">Income</span>
            <span>{formatMoney(month.totalIncome, currency)}</span>
          </div>
          <div className="d-flex justify-content-between mb-2">
            <span className="text-muted">Expenses</span>
            <span>{formatMoney(month.totalExpense, currency)}</span>
          </div>
          <div className="d-flex justify-content-between align-items-start fw-semibold">
            <span>Savings this month</span>
            <span className="text-end">
              <SignedMoney value={month.savings} currency={currency} />
              <span className="d-block small fw-normal text-muted">{savingsWord(month.savings)}</span>
            </span>
          </div>
          <div className="small text-muted mb-2">Savings = income minus expenses</div>

          <hr />
          <h4 className="small text-uppercase text-muted">Balance in the account</h4>
          <BalanceLine
            label="Opening balance"
            value={month.openingBalance}
            source={month.openingBalanceSource}
            currency={currency}
          />
          <BalanceLine
            label="Closing balance"
            value={month.closingBalance}
            source={month.closingBalanceSource}
            currency={currency}
          />

          {month.warnings && month.warnings.length > 0 && (
            <div className="alert alert-warning py-2 small mt-3 mb-0" role="status">
              <strong>Check this month</strong>
              <ul className="mb-0">
                {month.warnings.map((warning, index) => (
                  <li key={index}>{warning}</li>
                ))}
              </ul>
            </div>
          )}
        </div>
        <div className="card-footer bg-transparent">
          <Link to={`/transactions?${query}`} className="btn btn-sm btn-outline-primary">
            View transactions
          </Link>
        </div>
      </article>
    </div>
  );
}

function MonthTable({ months, currency }) {
  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle" data-testid="month-table">
        <thead>
          <tr>
            <th scope="col">Month</th>
            <th scope="col" className="text-end">Income</th>
            <th scope="col" className="text-end">Expenses</th>
            <th scope="col" className="text-end">Savings</th>
            <th scope="col" className="text-end">Opening balance</th>
            <th scope="col" className="text-end">Closing balance</th>
            <th scope="col" className="text-end">Transactions</th>
            <th scope="col">Notes</th>
          </tr>
        </thead>
        <tbody>
          {months.map((month) => {
            const dates = monthDates(month);
            const query = new URLSearchParams({ from: dates.from, to: dates.to }).toString();
            return (
              <tr key={monthKey(month)}>
                <td className="text-nowrap">
                  <Link to={`/transactions?${query}`}>{month.label}</Link>
                </td>
                <td className="text-end text-nowrap">{formatMoney(month.totalIncome, currency)}</td>
                <td className="text-end text-nowrap">{formatMoney(month.totalExpense, currency)}</td>
                <td className="text-end text-nowrap"><SignedMoney value={month.savings} currency={currency} /></td>
                <td className="text-end text-nowrap">
                  {isMissing(month.openingBalance) ? 'Not available' : formatMoney(month.openingBalance, currency)}
                </td>
                <td className="text-end text-nowrap">
                  {isMissing(month.closingBalance) ? 'Not available' : formatMoney(month.closingBalance, currency)}
                </td>
                <td className="text-end">{month.transactionCount}</td>
                <td>
                  {month.warnings && month.warnings.length > 0 ? (
                    <span className="badge text-bg-warning" title={month.warnings.join(' ')}>
                      {month.warnings.length} warning(s)
                    </span>
                  ) : (
                    '-'
                  )}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

// ---------- categories ----------

function CategoryList({ title, items, currency, barClass, testId }) {
  return (
    <div className="col-12 col-lg-6 mb-3">
      <div className="card card-body h-100" data-testid={testId}>
        <h3 className="h6">{title}</h3>
        {(!items || items.length === 0) && <p className="text-muted mb-0">Nothing in this period.</p>}
        {items && items.length > 0 && (
          <ul className="list-unstyled mb-0">
            {items.map((item) => (
              <li key={item.categoryId} className="mb-2">
                <div className="d-flex justify-content-between">
                  <span>
                    {item.category} <span className="text-muted small">({item.transactionCount})</span>
                  </span>
                  <span className="text-nowrap">
                    {formatMoney(item.amount, currency)} <span className="text-muted small">
                      {percentFormat.format(item.percentage)}%
                    </span>
                  </span>
                </div>
                <div
                  className="progress"
                  role="progressbar"
                  aria-label={`${item.category} share`}
                  aria-valuenow={item.percentage}
                  aria-valuemin={0}
                  aria-valuemax={100}
                  style={{ height: '8px' }}
                >
                  <div className={`progress-bar ${barClass}`} style={{ width: `${item.percentage}%` }} />
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}

// ---------- the page ----------

export default function MonthlyAnalysis() {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();

  // from, to and view live in the URL. A value that is not yyyy-MM is ignored.
  const rawFrom = searchParams.get('from') ?? '';
  const rawTo = searchParams.get('to') ?? '';
  const from = MONTH_PATTERN.test(rawFrom) ? rawFrom : '';
  const to = MONTH_PATTERN.test(rawTo) ? rawTo : '';
  const view = searchParams.get('view') === 'table' ? 'table' : 'cards';
  const hasRange = Boolean(from || to);

  // yyyy-MM texts compare correctly as plain strings
  const rangeInvalid = Boolean(from && to && from > to);
  const requestKey = rangeInvalid ? null : JSON.stringify({ from, to });

  const [result, setResult] = useState({ key: undefined, data: null, error: null });

  useEffect(() => {
    if (requestKey === null) {
      return undefined;
    }
    let cancelled = false;
    const range = JSON.parse(requestKey);
    const query = {};
    if (range.from) {
      query.from = range.from;
    }
    if (range.to) {
      query.to = range.to;
    }

    let insightsYear;
    let insightsMonth;
    if (range.to) {
      const [year, month] = range.to.split('-');
      insightsYear = Number(year);
      insightsMonth = Number(month);
    }

    Promise.all([getMonthlySummary(query), getOverview(query), getCategorySummary(query), getInsights(insightsYear, insightsMonth).catch(() => null)])
      .then(([summary, overview, categories, insights]) => {
        if (!cancelled) {
          setResult({ key: requestKey, data: { summary, overview, categories, insights }, error: null });
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setResult({ key: requestKey, data: null, error });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [requestKey]);

  const loading = requestKey !== null && result.key !== requestKey;
  const data = loading ? null : result.data;
  const error = loading ? null : result.error;

  const months = data?.summary?.months ?? [];
  const currency = data?.summary?.currency ?? 'INR';
  const monthsWithWarnings = months.filter((month) => month.warnings && month.warnings.length > 0).length;

  const updateParams = (changes) => {
    const next = new URLSearchParams(searchParams);
    Object.entries(changes).forEach(([key, value]) => {
      if (value === '' || value === null || value === undefined) {
        next.delete(key);
      } else {
        next.set(key, value);
      }
    });
    setSearchParams(next, { replace: true });
  };

  const clearRange = () => updateParams({ from: '', to: '' });

  return (
    <div className="container py-4">
      <h1 className="h3 mb-3">Monthly analysis</h1>

      {/* ---------- range and view ---------- */}
      <form className="card card-body mb-3" onSubmit={(event) => event.preventDefault()} aria-label="Range">
        <div className="row g-2 align-items-end">
          <div className="col-6 col-md-3">
            <label htmlFor="a-from" className="form-label small mb-1">From month</label>
            <input
              id="a-from"
              type="month"
              className="form-control"
              value={from}
              onChange={(event) => updateParams({ from: event.target.value })}
              data-testid="analysis-from"
            />
          </div>
          <div className="col-6 col-md-3">
            <label htmlFor="a-to" className="form-label small mb-1">To month</label>
            <input
              id="a-to"
              type="month"
              className="form-control"
              value={to}
              onChange={(event) => updateParams({ to: event.target.value })}
              data-testid="analysis-to"
            />
          </div>
          <div className="col-6 col-md-3">
            <button type="button" className="btn btn-outline-secondary w-100" onClick={clearRange} disabled={!hasRange}>
              All data
            </button>
          </div>
          <div className="col-6 col-md-3">
            <div className="btn-group w-100" role="group" aria-label="Show months as">
              <button
                type="button"
                className={`btn ${view === 'cards' ? 'btn-primary' : 'btn-outline-primary'}`}
                aria-pressed={view === 'cards'}
                onClick={() => updateParams({ view: '' })}
              >
                Cards
              </button>
              <button
                type="button"
                className={`btn ${view === 'table' ? 'btn-primary' : 'btn-outline-primary'}`}
                aria-pressed={view === 'table'}
                onClick={() => updateParams({ view: 'table' })}
              >
                Table
              </button>
            </div>
          </div>
        </div>
        <p className="text-muted small mt-2 mb-0">
          Leave both months empty to see all your data. <strong>Savings</strong> is what you kept in a month
          (income minus expenses). The <strong>balance</strong> is the money in the account according to the bank
          statement. They are different numbers.
        </p>
      </form>

      {rangeInvalid && (
        <div className="alert alert-warning" role="alert">
          The &quot;from&quot; month must not be after the &quot;to&quot; month.
        </div>
      )}

      {loading && <Spinner />}
      {error && <ErrorAlert message={getErrorMessage(error)} fieldErrors={getFieldErrors(error)} />}

      {data && months.length === 0 && (
        <EmptyState
          title="No data for this period"
          description={
            hasRange
              ? 'There are no transactions in the months you chose. Try a wider range.'
              : 'Upload a bank statement or add transactions to see your months here.'
          }
          actionLabel={hasRange ? 'Show all data' : 'Upload a statement'}
          onAction={hasRange ? clearRange : () => navigate('/upload')}
        />
      )}

      {data && months.length > 0 && (
        <>
          {monthsWithWarnings > 0 && (
            <div className="alert alert-warning" role="status" data-testid="analysis-warning-banner">
              {monthsWithWarnings} month(s) have notes about the data (for example a missing statement or a balance
              that does not add up). Read the notes on the month below.
            </div>
          )}

          <OverviewPanel overview={data.overview} currency={currency} />

          <section aria-label="Insights" className="mb-4">
            <InsightsPanel insights={data.insights ?? null} loading={false} error="" />
          </section>

          <section aria-label="Charts" className="mb-4">
            <div className="row g-3">
              <div className="col-12 col-xl-6">
                <IncomeExpenseChart months={months} currency={currency} />
              </div>
              <div className="col-12 col-xl-6">
                <SavingsTrendChart months={months} currency={currency} />
              </div>
            </div>
          </section>

          <section aria-label="More charts" className="mb-4">
            <div className="row g-3">
              <div className="col-12 col-xl-6">
                <SpendingTrendChart months={months} currency={currency} />
              </div>
              <div className="col-12 col-xl-6">
                <BalanceTrendChart months={months} currency={currency} />
              </div>
              <div className="col-12">
                <ExpenseCategoryChart categories={data.categories.expenseCategories} currency={currency} />
              </div>
            </div>
          </section>

          <section aria-label="Months" className="mb-4">
            <h2 className="h5">Month by month</h2>
            {view === 'cards' ? (
              <div className="row g-3">
                {months.map((month) => (
                  <MonthCard key={monthKey(month)} month={month} currency={currency} />
                ))}
              </div>
            ) : (
              <MonthTable months={months} currency={currency} />
            )}
          </section>

          <section aria-label="Categories">
            <h2 className="h5">By category</h2>
            <div className="row">
              <CategoryList
                title="Where the money went (expenses)"
                items={data.categories.expenseCategories}
                currency={currency}
                barClass="bg-danger"
                testId="category-expenses"
              />
              <CategoryList
                title="Where the money came from (income)"
                items={data.categories.incomeCategories}
                currency={currency}
                barClass="bg-success"
                testId="category-income"
              />
            </div>
          </section>
        </>
      )}
    </div>
  );
}