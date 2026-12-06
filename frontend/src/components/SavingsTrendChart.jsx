import { useState } from 'react';
import { CartesianGrid, Legend, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import ChartCard from './ChartCard';
import { toChartRows, compactNumber } from '../utils/chartData';
import { formatMoney } from '../utils/format';

export function SavingsTrendChart({ months, currency }) {
  const [showTable, setShowTable] = useState(false);
  const rows = toChartRows(months);

  return (
    <ChartCard
      title="Savings trend (income minus expenses)"
      isEmpty={rows.length === 0}
      testId="chart-savings-trend"
    >
      <div role="img" aria-label="Line chart of savings for each month">
        <ResponsiveContainer width="100%" height={300}>
          <LineChart data={rows}>
            <CartesianGrid strokeDasharray="3 3" />
            <XAxis dataKey="label" />
            <YAxis tickFormatter={compactNumber} />
            <Tooltip formatter={(value) => formatMoney(value, currency)} />
            <Legend />
            <ReferenceLine y={0} stroke="#6c757d" />
            <Line
              type="monotone"
              dataKey="savings"
              name="Savings"
              stroke="#0d6efd"
              strokeWidth={2}
              strokeDasharray="6 3"
              dot={{ r: 5 }}
              activeDot={{ r: 7 }}
            />
          </LineChart>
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
                <th scope="col" className="text-end">Savings</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.key}>
                  <td>{row.label}</td>
                  <td className="text-end text-nowrap">
                    {row.savings > 0 ? '+ ' : ''}
                    {formatMoney(row.savings, currency)}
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

export default SavingsTrendChart;
