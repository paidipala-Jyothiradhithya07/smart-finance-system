import { useState } from 'react';
import { Area, AreaChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import ChartCard from './ChartCard';
import { toChartRows, compactNumber } from '../utils/chartData';
import { formatMoney } from '../utils/format';

export function SpendingTrendChart({ months, currency }) {
  const [showTable, setShowTable] = useState(false);
  const rows = toChartRows(months);

  return (
    <ChartCard
      title="Monthly spending trend"
      isEmpty={rows.length === 0}
      testId="chart-spending-trend"
    >
      <div role="img" aria-label="Area chart of expenses for each month">
        <ResponsiveContainer width="100%" height={300}>
          <AreaChart data={rows}>
            <CartesianGrid strokeDasharray="3 3" />
            <XAxis dataKey="label" />
            <YAxis tickFormatter={compactNumber} />
            <Tooltip formatter={(value) => formatMoney(value, currency)} />
            <Legend />
            <Area
              type="monotone"
              dataKey="expense"
              name="Expenses"
              stroke="#dc3545"
              fill="#f8d7da"
              strokeWidth={2}
              dot={{ r: 5 }}
            />
          </AreaChart>
        </ResponsiveContainer>
      </div>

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
                <th scope="col" className="text-end">Expenses</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.key}>
                  <td>{row.label}</td>
                  <td className="text-end text-nowrap">{formatMoney(row.expense, currency)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </ChartCard>
  );
}

export default SpendingTrendChart;
