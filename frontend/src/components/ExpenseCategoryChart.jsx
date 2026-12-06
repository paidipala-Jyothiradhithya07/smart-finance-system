import { useState } from 'react';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import ChartCard from './ChartCard';
import { compactNumber } from '../utils/chartData';
import { formatMoney } from '../utils/format';

const percentFormat = new Intl.NumberFormat('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

export function ExpenseCategoryChart({ categories, currency }) {
  const [showTable, setShowTable] = useState(false);
  const rows = Array.isArray(categories)
    ? categories.map((c) => ({ name: c.category, amount: c.amount, percentage: c.percentage }))
    : [];
  const chartHeight = Math.max(220, rows.length * 36);

  return (
    <ChartCard
      title="Expenses by category"
      isEmpty={rows.length === 0}
      emptyText="No expenses in this period."
      testId="chart-expense-categories"
    >
      <div role="img" aria-label="Horizontal bar chart of expenses by category">
        <ResponsiveContainer width="100%" height={chartHeight}>
          <BarChart data={rows} layout="vertical">
            <CartesianGrid strokeDasharray="3 3" />
            <XAxis type="number" tickFormatter={compactNumber} />
            <YAxis type="category" dataKey="name" width={110} />
            <Tooltip formatter={(value) => formatMoney(value, currency)} />
            <Bar
              dataKey="amount"
              name="Amount"
              fill="#dc3545"
              stroke="#842029"
              strokeWidth={2}
            />
          </BarChart>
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
                <th scope="col">Category</th>
                <th scope="col" className="text-end">Amount</th>
                <th scope="col" className="text-end">Share</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.name}>
                  <td>{row.name}</td>
                  <td className="text-end text-nowrap">{formatMoney(row.amount, currency)}</td>
                  <td className="text-end text-nowrap">
                    {row.percentage === null || row.percentage === undefined
                      ? '-'
                      : `${percentFormat.format(row.percentage)}%`}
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

export default ExpenseCategoryChart;
