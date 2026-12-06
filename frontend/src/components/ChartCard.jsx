export function ChartCard({
  title,
  loading = false,
  error = null,
  isEmpty = false,
  emptyText,
  testId,
  children,
}) {
  let content;

  if (loading) {
    content = (
      <div className="d-flex justify-content-center py-4">
        <div className="spinner-border" role="status">
          <span className="visually-hidden">Loading chart</span>
        </div>
      </div>
    );
  } else if (typeof error === 'string' && error.length > 0) {
    content = (
      <div className="alert alert-danger" role="alert">
        {error}
      </div>
    );
  } else if (isEmpty) {
    content = <p className="text-muted mb-0">{emptyText ?? 'No data for this period.'}</p>;
  } else {
    content = children;
  }

  return (
    <div className="card shadow-sm border-0" data-testid={testId}>
      <div className="card-body">
        <h2 className="h6 card-title mb-3">{title}</h2>
        {content}
      </div>
    </div>
  );
}

export default ChartCard;
