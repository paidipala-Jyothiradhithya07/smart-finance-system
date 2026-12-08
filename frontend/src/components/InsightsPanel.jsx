import ChartCard from './ChartCard';

export function InsightsPanel({ insights = null, loading = false, error = '' }) {
  const facts = Array.isArray(insights?.facts) ? insights.facts : [];
  const suggestions = Array.isArray(insights?.suggestions) ? insights.suggestions : [];

  return (
    <ChartCard
      title={insights?.label ? `Insights for ${insights.label}` : 'Insights'}
      loading={loading}
      error={error}
      isEmpty={!insights || !insights.facts || insights.facts.length === 0}
      emptyText="No insights yet. Add or import transactions."
      testId="insights-panel"
    >
      <h3 className="h6 text-muted">Calculated from your transactions</h3>
      <ul className="list-group list-group-flush">
        {facts.map((fact) => (
          <li
            key={fact.code}
            className="list-group-item"
            data-testid={`insight-${fact.code}`}
          >
            {fact.message}
          </li>
        ))}
      </ul>

      {suggestions.length > 0 && (
        <>
          <h3 className="h6 text-muted mt-3">Suggestions (options, not advice)</h3>
          <ul className="list-group list-group-flush">
            {suggestions.map((suggestion) => (
              <li
                key={suggestion.code}
                className="list-group-item"
                data-testid={`insight-${suggestion.code}`}
              >
                {suggestion.message}
              </li>
            ))}
          </ul>
        </>
      )}
    </ChartCard>
  );
}

export default InsightsPanel;
