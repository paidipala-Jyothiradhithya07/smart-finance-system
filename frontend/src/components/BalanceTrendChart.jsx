import { useState } from 'react';
import { CartesianGrid, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import ChartCard from './ChartCard';
import { toChartRows, compactNumber } from '../utils/chartData';
import { formatMoney } from '../utils/format';

export function BalanceTrendChart({ months, currency }) {
  const [showTable, setShowTable] = useState(false);
  const rows = toChartRows(months).map((r) => ({ ...r, closingBalance: r.closingBalance ?? null }));
  const hasBalance = rows.some((r) => r.closingBalance !== null);
  const hasGaps = rows.some((r) => r.closingBalance === null);

  return (
    <ChartCard
      title="Account balance at month end"
      isEmpty={!hasBalance}
      emptyText="No balance information in your statements."
      testId="chart-balance-trend"
    >
      <p className="small text-muted mb-3">Balance in the account, not savings.</p>
      <div role="img" aria-label="Line chart of the account balance at the end of each month">
        <ResponsiveContainer width="100%" height={300}>
          <LineChart data={rows}>
            <CartesianGrid strokeDasharray="3 3" />
            <XAxis dataKey="label" />
            <YAxis tickFormatter={compactNumber} />
            <Tooltip formatter={(value) => formatMoney(value, currency)} />
            <Legend />
            <Line
              type="monotone"
              dataKey="closingBalance"
              name="Closing balance"
              stroke="#6f42c1"
              strokeWidth={2}
              dot={{ r: 5 }}
              activeDot={{ r: 7 }}
              connectNulls={false}
            />
          </LineChart>
        </ResponsiveContainer>
      </div>

      {hasGaps && (
        <p className="small text-muted mt-2 mb-0">
          Gaps in the line mean the bank balance is not available for that month.
        </p>
      )}

      <button
        type="button"
        className="btn btn-sm btn-outline-secondary mt-2"
        aria-pressed={showTable}
        onClick={() => setShowTable((prev) => !prev)}
      >
        View as table
      </button>

      {showTable && (
        <div className="table-responsive mt-3">
          <table className="table table-sm align-middle mb-0">
            <thead className="table-light">
              <tr>
                <th scope="col">Month</th>
                <th scope="col" className="text-end">Closing balance</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.key}>
                  <td>{row.label}</td>
                  <td className="text-end text-nowrap">
                    {row.closingBalance === null ? 'Not available' : formatMoney(row.closingBalance, currency)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </ChartCard>
  );
}

export default BalanceTrendChart;
