import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import { getMonthlySummary } from '../api/statements';
import { getErrorMessage, getFieldErrors } from '../utils/errors';
import { formatMoney } from '../utils/format';
import Spinner from '../components/Spinner';
import ErrorAlert from '../components/ErrorAlert';
import EmptyState from '../components/EmptyState';

export default function Analysis() {
  const navigate = useNavigate();
  const { user } = useAuth();
  const currency = user?.currency ?? 'INR';

  const [fromMonth, setFromMonth] = useState('');
  const [toMonth, setToMonth] = useState('');
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const handleAnalyze = async () => {
    if (!fromMonth || !toMonth) return;
    setLoading(true);
    setError(null);
    try {
      const response = await getMonthlySummary(fromMonth, toMonth);
      setData(response);
    } catch (err) {
      setError(err);
      setData(null);
    } finally {
      setLoading(false);
    }
  };

  const months = data?.months ?? [];
  const hasData = months.length > 0;

  return (
    <div className="container py-4">
      <h1 className="h3 mb-3">Monthly analysis</h1>

      {/* ---------- date range picker ---------- */}
      <div className="card card-body mb-4">
        <div className="row g-3 align-items-end">
          <div className="col-md-4">
            <label htmlFor="from-month" className="form-label">From month</label>
            <input
              id="from-month"
              type="month"
              className="form-control"
              value={fromMonth}
              onChange={(e) => setFromMonth(e.target.value)}
            />
          </div>
          <div className="col-md-4">
            <label htmlFor="to-month" className="form-label">To month</label>
            <input
              id="to-month"
              type="month"
              className="form-control"
              value={toMonth}
              onChange={(e) => setToMonth(e.target.value)}
            />
          </div>
          <div className="col-md-4">
            <button
              type="button"
              className="btn btn-primary w-100"
              onClick={handleAnalyze}
              disabled={loading || !fromMonth || !toMonth}
            >
              {loading ? 'Analyzing...' : 'Analyze'}
            </button>
          </div>
        </div>
      </div>

      {error && (
        <ErrorAlert
          message={getErrorMessage(error)}
          fieldErrors={getFieldErrors(error)}
        />
      )}
      {loading && <Spinner label="Analyzing..." />}

      {!loading && !error && !hasData && (
        <EmptyState
          title="No data yet"
          description="Choose a date range and click Analyze to see your monthly summary."
        />
      )}

      {/* ---------- results ---------- */}
      {data && hasData && (
        <>
          {/* Overview panel */}
          <div className="row g-3 mb-4">
            <div className="col-md-3">
              <div className="card text-center">
                <div className="card-body">
                  <h6 className="card-subtitle text-muted">Total Income</h6>
                  <h4 className="card-title text-success">{formatMoney(data.totalIncome, currency)}</h4>
                </div>
              </div>
            </div>
            <div className="col-md-3">
              <div className="card text-center">
                <div className="card-body">
                  <h6 className="card-subtitle text-muted">Total Expenses</h6>
                  <h4 className="card-title text-danger">{formatMoney(data.totalExpenses, currency)}</h4>
                </div>
              </div>
            </div>
            <div className="col-md-3">
              <div className="card text-center">
                <div className="card-body">
                  <h6 className="card-subtitle text-muted">Net Savings</h6>
                  <h4 className="card-title">{formatMoney(data.netSavings, currency)}</h4>
                </div>
              </div>
            </div>
            <div className="col-md-3">
              <div className="card text-center">
                <div className="card-body">
                  <h6 className="card-subtitle text-muted">Closing Balance</h6>
                  <h4 className="card-title">{formatMoney(data.closingBalance, currency)}</h4>
                </div>
              </div>
            </div>
          </div>

          {/* Monthly cards: one per month, savings + balance shown separately, with warnings */}
          <h2 className="h5 mb-3">Monthly breakdown</h2>
          <div className="row g-3 mb-4">
            {months.map((month) => (
              <div key={month.month} className="col-md-4">
                <div className="card h-100">
                  <div className="card-header">
                    <strong>{month.monthLabel}</strong>
                  </div>
                  <div className="card-body">
                    <p className="mb-1">
                      <span className="text-muted">Income:</span>{' '}
                      <strong className="text-success">{formatMoney(month.income, currency)}</strong>
                    </p>
                    <p className="mb-1">
                      <span className="text-muted">Expenses:</span>{' '}
                      <strong className="text-danger">{formatMoney(month.expenses, currency)}</strong>
                    </p>
                    <p className="mb-1">
                      <span className="text-muted">Savings:</span>{' '}
                      <strong>{formatMoney(month.savings, currency)}</strong>
                    </p>
                    <p className="mb-2">
                      <span className="text-muted">Closing balance:</span>{' '}
                      <strong>{formatMoney(month.closingBalance, currency)}</strong>
                    </p>
                    {month.warnings && month.warnings.length > 0 && (
                      <div className="alert alert-warning py-2 px-3 small">
                        <ul className="mb-0">
                          {month.warnings.map((w, i) => (
                            <li key={i}>{w}</li>
                          ))}
                        </ul>
                      </div>
                    )}
                  </div>
                  <div className="card-footer">
                    <button
                      type="button"
                      className="btn btn-sm btn-outline-primary w-100"
                      onClick={() => navigate(`/transactions?month=${month.month}`)}
                    >
                      View transactions
                    </button>
                  </div>
                </div>
              </div>
            ))}
          </div>

          {/* Category breakdown table */}
          {data.categoryBreakdown && data.categoryBreakdown.length > 0 && (
            <>
              <h2 className="h5 mb-3">Category breakdown</h2>
              <div className="table-responsive mb-4">
                <table className="table table-hover">
                  <thead>
                    <tr>
                      <th scope="col">Category</th>
                      <th scope="col" className="text-end">Amount</th>
                      <th scope="col" className="text-end">Transactions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.categoryBreakdown.map((cat) => (
                      <tr key={cat.category}>
                        <td>{cat.category}</td>
                        <td className="text-end">{formatMoney(cat.amount, currency)}</td>
                        <td className="text-end">{cat.count}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </>
      )}
    </div>
  );
}