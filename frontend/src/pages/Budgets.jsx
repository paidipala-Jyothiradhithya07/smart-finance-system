import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import { getBudgets, createBudget, updateBudget, deleteBudget } from '../api/budgets';
import { listCategories } from '../api/settings';
import { getErrorMessage, getFieldErrors } from '../utils/errors';
import { formatMoney } from '../utils/format';
import Spinner from '../components/Spinner';
import ErrorAlert from '../components/ErrorAlert';
import ConfirmDialog from '../components/ConfirmDialog';

const MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/;
const AMOUNT_PATTERN = /^\d{1,13}(\.\d{1,2})?$/;

const STATUS_BADGES = {
  OK: { label: 'OK', className: 'bg-success', barClass: 'bg-success' },
  WARNING: { label: 'Warning', className: 'bg-warning text-dark', barClass: 'bg-warning' },
  EXCEEDED: { label: 'Exceeded', className: 'bg-danger', barClass: 'bg-danger' },
};

function getCurrentMonth() {
  const now = new Date();
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  return `${year}-${month}`;
}

function validateAmount(text) {
  const trimmed = text.trim();
  if (!trimmed) {
    return 'Amount is required.';
  }
  if (!AMOUNT_PATTERN.test(trimmed)) {
    return 'Enter an amount with up to 13 digits and 2 decimal places.';
  }
  if (!/[1-9]/.test(trimmed)) {
    return 'Amount must be greater than zero.';
  }
  return '';
}

function renderStatusBadge(status) {
  if (status === null || status === undefined) {
    return null;
  }
  const config = STATUS_BADGES[status] ?? {
    label: status,
    className: 'bg-secondary',
  };
  return <span className={`badge ${config.className}`}>{config.label}</span>;
}

export default function Budgets() {
  const { user } = useAuth();
  const currency = user?.currency ?? 'INR';

  const [searchParams, setSearchParams] = useSearchParams();
  const rawMonth = searchParams.get('month');
  const selectedMonth = rawMonth && MONTH_PATTERN.test(rawMonth) ? rawMonth : getCurrentMonth();
  const [yearStr, monthStr] = selectedMonth.split('-');
  const year = Number(yearStr);
  const month = Number(monthStr);

  const [reloadKey, setReloadKey] = useState(0);
  const budgetsRequestKey = `${year}-${month}-${reloadKey}`;

  const [budgetsState, setBudgetsState] = useState({
    key: '',
    data: null,
    error: null,
  });

  const [categoriesState, setCategoriesState] = useState({
    loaded: false,
    categories: [],
    error: null,
  });

  const [selectedCategoryId, setSelectedCategoryId] = useState('');
  const [newAmount, setNewAmount] = useState('');
  const [addFieldErrors, setAddFieldErrors] = useState({});
  const [adding, setAdding] = useState(false);

  const [editingId, setEditingId] = useState(null);
  const [editAmount, setEditAmount] = useState('');
  const [editError, setEditError] = useState('');
  const [savingEdit, setSavingEdit] = useState(false);

  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const [actionError, setActionError] = useState(null);

  useEffect(() => {
    let cancelled = false;
    const requestKey = `${year}-${month}-${reloadKey}`;

    getBudgets(year, month)
      .then((data) => {
        if (cancelled) return;
        setBudgetsState({
          key: requestKey,
          data,
          error: null,
        });
      })
      .catch((err) => {
        if (cancelled) return;
        setBudgetsState({
          key: requestKey,
          data: null,
          error: err,
        });
      });

    return () => {
      cancelled = true;
    };
  }, [year, month, reloadKey]);

  useEffect(() => {
    let cancelled = false;

    listCategories()
      .then((data) => {
        if (cancelled) return;
        setCategoriesState({
          loaded: true,
          categories: Array.isArray(data) ? data : [],
          error: null,
        });
      })
      .catch((err) => {
        if (cancelled) return;
        setCategoriesState({
          loaded: true,
          categories: [],
          error: err,
        });
      });

    return () => {
      cancelled = true;
    };
  }, []);

  const budgetsLoading = budgetsState.key !== budgetsRequestKey;
  const budgetsData = budgetsLoading ? null : budgetsState.data;
  const budgetsError = budgetsLoading ? null : budgetsState.error;
  const budgets = Array.isArray(budgetsData?.budgets) ? budgetsData.budgets : [];
  const eligibleCategories = categoriesState.categories.filter((c) => c.type !== 'INCOME');
  const busy = adding || savingEdit || deleting;

  const handleMonthChange = (e) => {
    const nextMonth = e.target.value;
    const nextParams = new URLSearchParams(searchParams);
    if (MONTH_PATTERN.test(nextMonth)) {
      nextParams.set('month', nextMonth);
      setSearchParams(nextParams, { replace: true });
    } else if (!nextMonth) {
      nextParams.delete('month');
      setSearchParams(nextParams, { replace: true });
    }
    setEditingId(null);
    setEditAmount('');
    setEditError('');
    setActionError(null);
    setAddFieldErrors((prev) => {
      if (!prev.budgetMonth) return prev;
      const next = { ...prev };
      delete next.budgetMonth;
      return next;
    });
  };

  const handleStartEdit = (item) => {
    const currentAmount = item.amount ?? item.budget;
    setEditingId(item.id);
    setEditAmount(currentAmount !== null && currentAmount !== undefined ? String(currentAmount) : '');
    setEditError('');
    setActionError(null);
  };

  const handleCancelEdit = () => {
    setEditingId(null);
    setEditAmount('');
    setEditError('');
  };

  const handleSaveEdit = async (e, id) => {
    e.preventDefault();
    const amountError = validateAmount(editAmount);
    if (amountError) {
      setEditError(amountError);
      return;
    }

    setSavingEdit(true);
    setEditError('');
    setActionError(null);
    try {
      await updateBudget(id, Number(editAmount.trim()));
      setEditingId(null);
      setEditAmount('');
      setReloadKey((k) => k + 1);
    } catch (err) {
      const fieldErrs = getFieldErrors(err);
      setActionError({
        message: getErrorMessage(err),
        fieldErrors: fieldErrs,
      });
      if (fieldErrs.amount) {
        setEditError(fieldErrs.amount);
      }
    } finally {
      setSavingEdit(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    setActionError(null);
    try {
      await deleteBudget(deleteTarget.id);
      if (editingId === deleteTarget.id) {
        setEditingId(null);
        setEditAmount('');
        setEditError('');
      }
      setDeleteTarget(null);
      setReloadKey((k) => k + 1);
    } catch (err) {
      setActionError({
        message: getErrorMessage(err),
        fieldErrors: getFieldErrors(err),
      });
      setDeleteTarget(null);
    } finally {
      setDeleting(false);
    }
  };

  const handleAddSubmit = async (e) => {
    e.preventDefault();
    const problems = {};
    if (!selectedCategoryId) {
      problems.categoryId = 'Choose a category.';
    }
    const amountError = validateAmount(newAmount);
    if (amountError) {
      problems.amount = amountError;
    }
    if (Object.keys(problems).length > 0) {
      setAddFieldErrors(problems);
      return;
    }

    setAdding(true);
    setAddFieldErrors({});
    setActionError(null);
    try {
      await createBudget({
        categoryId: Number(selectedCategoryId),
        budgetYear: year,
        budgetMonth: month,
        amount: Number(newAmount.trim()),
      });
      setSelectedCategoryId('');
      setNewAmount('');
      setReloadKey((k) => k + 1);
    } catch (err) {
      const fieldErrs = getFieldErrors(err);
      setActionError({
        message: getErrorMessage(err),
        fieldErrors: fieldErrs,
      });
      setAddFieldErrors(fieldErrs);
    } finally {
      setAdding(false);
    }
  };

  return (
    <div className="py-2">
      <div className="d-flex flex-column flex-sm-row justify-content-between align-items-sm-end gap-3 mb-4">
        <h1 className="h3 fw-bold mb-0">Budgets</h1>
        <div style={{ minWidth: '180px' }}>
          <label htmlFor="budget-month" className="form-label mb-1">
            Month
          </label>
          <input
            type="month"
            id="budget-month"
            data-testid="budget-month"
            className={`form-control${addFieldErrors.budgetMonth ? ' is-invalid' : ''}`}
            value={selectedMonth}
            onChange={handleMonthChange}
          />
          {addFieldErrors.budgetMonth && (
            <div className="invalid-feedback d-block">{addFieldErrors.budgetMonth}</div>
          )}
        </div>
      </div>

      {budgetsError && (
        <ErrorAlert
          message={getErrorMessage(budgetsError)}
          fieldErrors={getFieldErrors(budgetsError)}
        />
      )}

      {categoriesState.error && (
        <ErrorAlert
          message={getErrorMessage(categoriesState.error)}
          fieldErrors={getFieldErrors(categoriesState.error)}
        />
      )}

      {actionError && (
        <ErrorAlert message={actionError.message} fieldErrors={actionError.fieldErrors} />
      )}

      {budgetsLoading && <Spinner />}

      {!budgetsLoading && !budgetsError && budgets.length > 0 && (
        <div className="row g-3 mb-4" data-testid="budget-summary">
          <div className="col-6 col-md-3">
            <div className="card h-100 shadow-sm border-0">
              <div className="card-body p-3">
                <div className="small text-muted mb-1">Total budget</div>
                <div className="fw-bold">{formatMoney(budgetsData.totalBudget, currency)}</div>
              </div>
            </div>
          </div>
          <div className="col-6 col-md-3">
            <div className="card h-100 shadow-sm border-0">
              <div className="card-body p-3">
                <div className="small text-muted mb-1">Total spent</div>
                <div className="fw-bold">{formatMoney(budgetsData.totalSpent, currency)}</div>
              </div>
            </div>
          </div>
          <div className="col-6 col-md-3">
            <div className="card h-100 shadow-sm border-0">
              <div className="card-body p-3">
                <div className="small text-muted mb-1">Remaining</div>
                <div className="fw-bold">{formatMoney(budgetsData.totalRemaining, currency)}</div>
              </div>
            </div>
          </div>
          <div className="col-6 col-md-3">
            <div className="card h-100 shadow-sm border-0">
              <div className="card-body p-3">
                <div className="small text-muted mb-1">Used</div>
                <div className="d-flex flex-wrap align-items-center gap-2">
                  <span className="fw-bold">{budgetsData.overallPercentUsed}%</span>
                  {budgetsData.overallStatus !== null &&
                    budgetsData.overallStatus !== undefined &&
                    renderStatusBadge(budgetsData.overallStatus)}
                </div>
              </div>
            </div>
          </div>
        </div>
      )}

      {!budgetsLoading && !budgetsError && budgets.length === 0 && (
        <div className="card shadow-sm border-0 mb-4">
          <div className="card-body text-muted">
            No budgets for this month yet. Add one below.
          </div>
        </div>
      )}

      {!budgetsLoading && !budgetsError && budgets.length > 0 && (
        <div className="d-flex flex-column gap-3 mb-4">
          {budgets.map((item) => {
            const budgetAmount = item.amount ?? item.budget;
            const rawPercent = item.percentUsed ?? 0;
            const barWidth = rawPercent > 100 ? 100 : rawPercent;
            const statusConfig = STATUS_BADGES[item.status] ?? {
              label: item.status,
              className: 'bg-secondary',
              barClass: 'bg-secondary',
            };
            const isEditing = editingId === item.id;

            return (
              <div
                key={item.id}
                className="card shadow-sm border-0"
                data-testid={`budget-row-${item.id}`}
              >
                <div className="card-body">
                  <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
                    <div className="d-flex align-items-center gap-2">
                      <h2 className="h6 fw-bold mb-0">{item.categoryName}</h2>
                      {renderStatusBadge(item.status)}
                    </div>
                    {!isEditing && (
                      <div className="d-flex flex-wrap gap-2">
                        <button
                          type="button"
                          className="btn btn-outline-primary btn-sm"
                          onClick={() => handleStartEdit(item)}
                          disabled={busy}
                        >
                          Edit amount
                        </button>
                        <button
                          type="button"
                          className="btn btn-outline-danger btn-sm"
                          onClick={() =>
                            setDeleteTarget({ id: item.id, categoryName: item.categoryName })
                          }
                          disabled={busy}
                        >
                          Delete
                        </button>
                      </div>
                    )}
                  </div>

                  <div className="row g-2 mb-3">
                    <div className="col-12 col-sm-4">
                      <div className="small text-muted">Budget</div>
                      {isEditing ? (
                        <form onSubmit={(e) => handleSaveEdit(e, item.id)} className="mt-1" noValidate>
                          <label htmlFor={`edit-budget-amount-${item.id}`} className="visually-hidden">
                            Budget amount
                          </label>
                          <input
                            type="text"
                            inputMode="decimal"
                            id={`edit-budget-amount-${item.id}`}
                            className={`form-control form-control-sm${editError ? ' is-invalid' : ''}`}
                            value={editAmount}
                            onChange={(e) => {
                              setEditAmount(e.target.value);
                              if (editError) setEditError('');
                            }}
                            disabled={busy}
                          />
                          {editError && (
                            <div className="invalid-feedback d-block">{editError}</div>
                          )}
                          <div className="d-flex gap-2 mt-2">
                            <button
                              type="submit"
                              className="btn btn-primary btn-sm"
                              disabled={busy}
                            >
                              Save
                            </button>
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              onClick={handleCancelEdit}
                              disabled={busy}
                            >
                              Cancel
                            </button>
                          </div>
                        </form>
                      ) : (
                        <div className="fw-semibold">{formatMoney(budgetAmount, currency)}</div>
                      )}
                    </div>
                    <div className="col-6 col-sm-4">
                      <div className="small text-muted">Spent</div>
                      <div className="fw-semibold">{formatMoney(item.spent, currency)}</div>
                    </div>
                    <div className="col-6 col-sm-4">
                      <div className="small text-muted">Remaining</div>
                      <div className="fw-semibold">{formatMoney(item.remaining, currency)}</div>
                    </div>
                  </div>

                  <div className="d-flex justify-content-between align-items-center small mb-1">
                    <span className="text-muted">Used</span>
                    <span className="fw-semibold">{item.percentUsed}%</span>
                  </div>
                  <div className="progress" style={{ height: '0.625rem' }}>
                    <div
                      className={`progress-bar ${statusConfig.barClass}`}
                      role="progressbar"
                      style={{ width: `${barWidth}%` }}
                      aria-valuenow={item.percentUsed}
                      aria-valuemin={0}
                      aria-valuemax={100}
                      aria-label={`${item.categoryName} budget used`}
                    />
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}

      <div className="card shadow-sm border-0">
        <div className="card-body">
          <h2 className="h5 mb-3">Add budget</h2>
          <form onSubmit={handleAddSubmit} noValidate>
            <div className="row g-3 align-items-start">
              <div className="col-12 col-md-5">
                <label htmlFor="budget-category" className="form-label">
                  Category
                </label>
                <select
                  id="budget-category"
                  data-testid="budget-category"
                  className={`form-select${addFieldErrors.categoryId ? ' is-invalid' : ''}`}
                  value={selectedCategoryId}
                  onChange={(e) => {
                    setSelectedCategoryId(e.target.value);
                    if (addFieldErrors.categoryId) {
                      setAddFieldErrors((prev) => {
                        const next = { ...prev };
                        delete next.categoryId;
                        return next;
                      });
                    }
                  }}
                  disabled={busy}
                >
                  <option value="">Choose a category...</option>
                  {eligibleCategories.map((category) => (
                    <option key={category.id} value={String(category.id)}>
                      {category.name}
                    </option>
                  ))}
                </select>
                {addFieldErrors.categoryId && (
                  <div className="invalid-feedback d-block">{addFieldErrors.categoryId}</div>
                )}
              </div>

              <div className="col-12 col-md-4">
                <label htmlFor="budget-amount" className="form-label">
                  Amount
                </label>
                <input
                  type="text"
                  inputMode="decimal"
                  id="budget-amount"
                  data-testid="budget-amount"
                  className={`form-control${addFieldErrors.amount ? ' is-invalid' : ''}`}
                  value={newAmount}
                  onChange={(e) => {
                    setNewAmount(e.target.value);
                    if (addFieldErrors.amount) {
                      setAddFieldErrors((prev) => {
                        const next = { ...prev };
                        delete next.amount;
                        return next;
                      });
                    }
                  }}
                  disabled={busy}
                  placeholder="e.g. 5000 or 250.50"
                />
                {addFieldErrors.amount && (
                  <div className="invalid-feedback d-block">{addFieldErrors.amount}</div>
                )}
              </div>

              <div className="col-12 col-md-3 pt-md-4 mt-md-2">
                <button
                  type="submit"
                  data-testid="budget-add"
                  className="btn btn-primary w-100"
                  disabled={busy}
                >
                  Add budget
                </button>
              </div>
            </div>
          </form>
        </div>
      </div>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete budget"
        message={
          deleteTarget
            ? `Are you sure you want to delete the budget for ${deleteTarget.categoryName}?`
            : ''
        }
        confirmLabel="Delete"
        cancelLabel="Cancel"
        busy={deleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => {
          if (!deleting) setDeleteTarget(null);
        }}
      />
    </div>
  );
}
