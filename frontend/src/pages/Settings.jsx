import { useEffect, useState } from 'react';
import { useAuth } from '../auth/useAuth';
import { getCurrencies, updateProfile, listCategories, createCategory, updateCategory, deleteCategory } from '../api/settings';
import { getErrorMessage, getFieldErrors } from '../utils/errors';
import Spinner from '../components/Spinner';
import ErrorAlert from '../components/ErrorAlert';
import EmptyState from '../components/EmptyState';

const CATEGORY_TYPE_OPTIONS = [
  { value: 'INCOME', label: 'Income' },
  { value: 'EXPENSE', label: 'Expense' },
  { value: 'BOTH', label: 'Both' },
];

const CATEGORY_TYPE_LABELS = {
  INCOME: 'Income',
  EXPENSE: 'Expense',
  BOTH: 'Both',
};

const CATEGORY_TYPE_BADGES = {
  INCOME: 'bg-success',
  EXPENSE: 'bg-danger',
  BOTH: 'bg-secondary',
};

export default function Settings() {
  const { user, setUser } = useAuth();

  // Profile state
  const [name, setName] = useState(() => user?.name ?? '');
  const [currency, setCurrency] = useState(() => user?.currency ?? '');
  const [profileSaving, setProfileSaving] = useState(false);
  const [profileSaved, setProfileSaved] = useState(false);
  const [profileError, setProfileError] = useState('');
  const [profileFieldErrors, setProfileFieldErrors] = useState({});

  // Currencies load state
  const [currenciesRequestKey] = useState(0);
  const [currenciesState, setCurrenciesState] = useState({
    key: -1,
    currencies: [],
    error: null,
  });

  // Categories load state
  const [reloadKey, setReloadKey] = useState(0);
  const [categoriesState, setCategoriesState] = useState({
    key: -1,
    categories: [],
    error: null,
  });

  // Add category form state
  const [newCategoryName, setNewCategoryName] = useState('');
  const [newCategoryType, setNewCategoryType] = useState('EXPENSE');
  const [addingCategory, setAddingCategory] = useState(false);
  const [addFieldErrors, setAddFieldErrors] = useState({});

  // Inline edit state
  const [editingId, setEditingId] = useState(null);
  const [editName, setEditName] = useState('');
  const [editType, setEditType] = useState('EXPENSE');
  const [savingCategoryId, setSavingCategoryId] = useState(null);
  const [editFieldErrors, setEditFieldErrors] = useState({});

  // Delete & action error state
  const [deletingCategoryId, setDeletingCategoryId] = useState(null);
  const [categoryActionError, setCategoryActionError] = useState('');
  const [categoryActionFieldErrors, setCategoryActionFieldErrors] = useState({});

  useEffect(() => {
    let cancelled = false;

    getCurrencies()
      .then((data) => {
        if (cancelled) return;
        const list = Array.isArray(data) ? data : (data?.currencies ?? []);
        setCurrenciesState({
          key: currenciesRequestKey,
          currencies: list,
          error: null,
        });
      })
      .catch((err) => {
        if (cancelled) return;
        setCurrenciesState((prev) => ({
          key: currenciesRequestKey,
          currencies: prev.currencies,
          error: err,
        }));
      });

    return () => {
      cancelled = true;
    };
  }, [currenciesRequestKey]);

  useEffect(() => {
    let cancelled = false;

    listCategories()
      .then((data) => {
        if (cancelled) return;
        setCategoriesState({
          key: reloadKey,
          categories: Array.isArray(data) ? data : [],
          error: null,
        });
      })
      .catch((err) => {
        if (cancelled) return;
        setCategoriesState((prev) => ({
          key: reloadKey,
          categories: prev.categories,
          error: err,
        }));
      });

    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  const currenciesLoading = currenciesState.key !== currenciesRequestKey;
  const categoriesLoading = categoriesState.key !== reloadKey;
  const currencies = currenciesState.currencies;
  const currenciesError = currenciesState.error;
  const categories = categoriesState.categories;
  const categoriesError = categoriesState.error;

  const defaultCategories = categories.filter((c) => Boolean(c.systemDefault));
  const myCategories = categories.filter((c) => !c.systemDefault);

  const handleProfileSubmit = async (e) => {
    e.preventDefault();
    setProfileSaved(false);
    setProfileError('');
    setProfileFieldErrors({});
    setProfileSaving(true);

    try {
      const updatedUser = await updateProfile(name, currency);
      setUser(updatedUser);
      if (updatedUser) {
        setName(updatedUser.name ?? name);
        setCurrency(updatedUser.currency ?? currency);
      }
      setProfileSaved(true);
    } catch (err) {
      setProfileError(getErrorMessage(err));
      setProfileFieldErrors(getFieldErrors(err));
    } finally {
      setProfileSaving(false);
    }
  };

  const handleAddCategory = async (e) => {
    e.preventDefault();
    setCategoryActionError('');
    setCategoryActionFieldErrors({});
    setAddFieldErrors({});
    setAddingCategory(true);

    try {
      await createCategory(newCategoryName, newCategoryType);
      setNewCategoryName('');
      setReloadKey((k) => k + 1);
    } catch (err) {
      const fields = getFieldErrors(err);
      setAddFieldErrors(fields);
      setCategoryActionError(getErrorMessage(err));
      setCategoryActionFieldErrors(fields);
    } finally {
      setAddingCategory(false);
    }
  };

  const startEdit = (category) => {
    setCategoryActionError('');
    setCategoryActionFieldErrors({});
    setEditFieldErrors({});
    setEditingId(category.id);
    setEditName(category.name ?? '');
    setEditType(category.type ?? 'EXPENSE');
  };

  const cancelEdit = () => {
    setEditingId(null);
    setEditName('');
    setEditType('EXPENSE');
    setEditFieldErrors({});
  };

  const handleSaveEdit = async (e, categoryId) => {
    e.preventDefault();
    setCategoryActionError('');
    setCategoryActionFieldErrors({});
    setEditFieldErrors({});
    setSavingCategoryId(categoryId);

    try {
      await updateCategory(categoryId, editName, editType);
      setEditingId(null);
      setReloadKey((k) => k + 1);
    } catch (err) {
      const fields = getFieldErrors(err);
      setEditFieldErrors(fields);
      setCategoryActionError(getErrorMessage(err));
      setCategoryActionFieldErrors(fields);
    } finally {
      setSavingCategoryId(null);
    }
  };

  const handleDeleteCategory = async (category) => {
    const confirmed = window.confirm(`Delete the category ${category.name}?`);
    if (!confirmed) {
      return;
    }

    setCategoryActionError('');
    setCategoryActionFieldErrors({});
    setDeletingCategoryId(category.id);

    try {
      await deleteCategory(category.id);
      if (editingId === category.id) {
        setEditingId(null);
      }
      setReloadKey((k) => k + 1);
    } catch (err) {
      setCategoryActionError(getErrorMessage(err));
      setCategoryActionFieldErrors(getFieldErrors(err));
    } finally {
      setDeletingCategoryId(null);
    }
  };

  return (
    <div className="container py-4">
      <h1 className="h3 mb-4">Settings</h1>

      {/* Card 1: Profile */}
      <div className="card mb-4">
        <div className="card-header">
          <h2 className="h5 mb-0">Profile</h2>
        </div>
        <div className="card-body">
          {profileSaved && (
            <div className="alert alert-success" role="status">
              Profile saved
            </div>
          )}

          {profileError && (
            <ErrorAlert message={profileError} fieldErrors={profileFieldErrors} />
          )}

          {currenciesError && (
            <ErrorAlert
              message={getErrorMessage(currenciesError)}
              fieldErrors={getFieldErrors(currenciesError)}
            />
          )}

          <form onSubmit={handleProfileSubmit} noValidate>
            <div className="mb-3">
              <label htmlFor="settings-name" className="form-label">
                Name
              </label>
              <input
                id="settings-name"
                data-testid="settings-name"
                type="text"
                className={`form-control ${profileFieldErrors.name ? 'is-invalid' : ''}`}
                value={name}
                onChange={(e) => setName(e.target.value)}
                maxLength={100}
                required
              />
              {profileFieldErrors.name && (
                <div className="invalid-feedback d-block">
                  {profileFieldErrors.name}
                </div>
              )}
            </div>

            <div className="mb-3">
              <label htmlFor="settings-email" className="form-label">
                Email
              </label>
              <input
                id="settings-email"
                type="text"
                className="form-control"
                value={user?.email ?? ''}
                readOnly
                disabled
              />
            </div>

            <div className="mb-3">
              <label htmlFor="settings-currency" className="form-label">
                Currency
              </label>
              <select
                id="settings-currency"
                data-testid="settings-currency"
                className={`form-select ${profileFieldErrors.currency ? 'is-invalid' : ''}`}
                value={currency}
                onChange={(e) => setCurrency(e.target.value)}
                disabled={currenciesLoading && currencies.length === 0}
              >
                {currencies.length === 0 && currency && (
                  <option value={currency}>{currency}</option>
                )}
                {currencies.map((c) => (
                  <option key={c.code} value={c.code}>
                    {`${c.code} - ${c.name} (${c.symbol})`}
                  </option>
                ))}
              </select>
              {profileFieldErrors.currency && (
                <div className="invalid-feedback d-block">
                  {profileFieldErrors.currency}
                </div>
              )}
              <div className="form-text text-muted">
                Changing the currency only changes the symbol shown. Your amounts are not converted.
              </div>
            </div>

            <button
              type="submit"
              data-testid="settings-save"
              className="btn btn-primary"
              disabled={profileSaving}
            >
              {profileSaving ? 'Saving...' : 'Save'}
            </button>
          </form>
        </div>
      </div>

      {/* Card 2: Categories */}
      <div className="card">
        <div className="card-header">
          <h2 className="h5 mb-0">Categories</h2>
        </div>
        <div className="card-body">
          {categoryActionError && (
            <ErrorAlert
              message={categoryActionError}
              fieldErrors={categoryActionFieldErrors}
            />
          )}

          {/* Add category form */}
          <form onSubmit={handleAddCategory} className="mb-4" noValidate>
            <div className="row g-2 align-items-start">
              <div className="col-12 col-sm-6">
                <label htmlFor="category-new-name" className="form-label">
                  Category name
                </label>
                <input
                  id="category-new-name"
                  data-testid="category-new-name"
                  type="text"
                  className={`form-control ${addFieldErrors.name ? 'is-invalid' : ''}`}
                  value={newCategoryName}
                  onChange={(e) => setNewCategoryName(e.target.value)}
                  maxLength={60}
                  required
                />
                {addFieldErrors.name && (
                  <div className="invalid-feedback d-block">
                    {addFieldErrors.name}
                  </div>
                )}
              </div>

              <div className="col-12 col-sm-3">
                <label htmlFor="category-new-type" className="form-label">
                  Type
                </label>
                <select
                  id="category-new-type"
                  data-testid="category-new-type"
                  className={`form-select ${addFieldErrors.type ? 'is-invalid' : ''}`}
                  value={newCategoryType}
                  onChange={(e) => setNewCategoryType(e.target.value)}
                >
                  {CATEGORY_TYPE_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
                {addFieldErrors.type && (
                  <div className="invalid-feedback d-block">
                    {addFieldErrors.type}
                  </div>
                )}
              </div>

              <div className="col-12 col-sm-3 d-grid align-self-sm-end">
                <button
                  type="submit"
                  data-testid="category-add"
                  className="btn btn-primary"
                  disabled={addingCategory}
                >
                  {addingCategory ? 'Adding...' : 'Add category'}
                </button>
              </div>
            </div>
          </form>

          {categoriesError && (
            <ErrorAlert
              message={getErrorMessage(categoriesError)}
              fieldErrors={getFieldErrors(categoriesError)}
            />
          )}

          {categoriesLoading && <Spinner label="Loading categories..." />}

          {!categoriesLoading && !categoriesError && categories.length === 0 && (
            <EmptyState
              title="No categories found"
              description="You have not added any categories yet."
            />
          )}

          {!categoriesLoading && categories.length > 0 && (
            <>
              <div className="mb-4">
                <h3 className="h6 mb-2">Default categories</h3>
                {defaultCategories.length === 0 ? (
                  <p className="text-muted small mb-0">No default categories.</p>
                ) : (
                  <ul className="list-group">
                    {defaultCategories.map((cat) => (
                      <li
                        key={cat.id}
                        className="list-group-item d-flex flex-wrap justify-content-between align-items-center gap-2"
                      >
                        <div className="d-flex flex-wrap align-items-center gap-2">
                          <span className="fw-medium">{cat.name}</span>
                          <span className={`badge ${CATEGORY_TYPE_BADGES[cat.type] ?? 'bg-secondary'}`}>
                            {CATEGORY_TYPE_LABELS[cat.type] ?? cat.type}
                          </span>
                        </div>
                        <span className="text-muted small">Default</span>
                      </li>
                    ))}
                  </ul>
                )}
              </div>

              <div>
                <h3 className="h6 mb-2">My categories</h3>
                {myCategories.length === 0 ? (
                  <p className="text-muted small mb-0">
                    You have not added any categories yet.
                  </p>
                ) : (
                  <ul className="list-group">
                    {myCategories.map((cat) => {
                      const isEditing = editingId === cat.id;
                      const isSaving = savingCategoryId === cat.id;
                      const isDeleting = deletingCategoryId === cat.id;

                      if (isEditing) {
                        const editNameId = `category-edit-name-${cat.id}`;
                        const editTypeId = `category-edit-type-${cat.id}`;

                        return (
                          <li key={cat.id} className="list-group-item">
                            <form
                              onSubmit={(e) => handleSaveEdit(e, cat.id)}
                              className="row g-2 align-items-start"
                              noValidate
                            >
                              <div className="col-12 col-sm-5">
                                <label htmlFor={editNameId} className="form-label small mb-1">
                                  Category name
                                </label>
                                <input
                                  id={editNameId}
                                  type="text"
                                  className={`form-control form-control-sm ${editFieldErrors.name ? 'is-invalid' : ''}`}
                                  value={editName}
                                  onChange={(e) => setEditName(e.target.value)}
                                  maxLength={60}
                                  required
                                />
                                {editFieldErrors.name && (
                                  <div className="invalid-feedback d-block">
                                    {editFieldErrors.name}
                                  </div>
                                )}
                              </div>

                              <div className="col-12 col-sm-3">
                                <label htmlFor={editTypeId} className="form-label small mb-1">
                                  Type
                                </label>
                                <select
                                  id={editTypeId}
                                  className={`form-select form-select-sm ${editFieldErrors.type ? 'is-invalid' : ''}`}
                                  value={editType}
                                  onChange={(e) => setEditType(e.target.value)}
                                >
                                  {CATEGORY_TYPE_OPTIONS.map((opt) => (
                                    <option key={opt.value} value={opt.value}>
                                      {opt.label}
                                    </option>
                                  ))}
                                </select>
                                {editFieldErrors.type && (
                                  <div className="invalid-feedback d-block">
                                    {editFieldErrors.type}
                                  </div>
                                )}
                              </div>

                              <div className="col-12 col-sm-4 d-flex gap-2 align-self-sm-end">
                                <button
                                  type="submit"
                                  className="btn btn-sm btn-primary"
                                  disabled={isSaving}
                                >
                                  {isSaving ? 'Saving...' : 'Save'}
                                </button>
                                <button
                                  type="button"
                                  className="btn btn-sm btn-outline-secondary"
                                  onClick={cancelEdit}
                                  disabled={isSaving}
                                >
                                  Cancel
                                </button>
                              </div>
                            </form>
                          </li>
                        );
                      }

                      return (
                        <li
                          key={cat.id}
                          className="list-group-item d-flex flex-wrap justify-content-between align-items-center gap-2"
                        >
                          <div className="d-flex flex-wrap align-items-center gap-2">
                            <span className="fw-medium">{cat.name}</span>
                            <span className={`badge ${CATEGORY_TYPE_BADGES[cat.type] ?? 'bg-secondary'}`}>
                              {CATEGORY_TYPE_LABELS[cat.type] ?? cat.type}
                            </span>
                          </div>
                          <div className="d-flex gap-2">
                            <button
                              type="button"
                              className="btn btn-sm btn-outline-primary"
                              onClick={() => startEdit(cat)}
                              disabled={isDeleting}
                            >
                              Edit
                            </button>
                            <button
                              type="button"
                              className="btn btn-sm btn-outline-danger"
                              onClick={() => handleDeleteCategory(cat)}
                              disabled={isDeleting}
                            >
                              {isDeleting ? 'Deleting...' : 'Delete'}
                            </button>
                          </div>
                        </li>
                      );
                    })}
                  </ul>
                )}
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
