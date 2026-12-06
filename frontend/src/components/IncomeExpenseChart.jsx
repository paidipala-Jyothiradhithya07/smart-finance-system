import { useState } from 'react';
import ChartCard from './ChartCard';
import { toChartRows } from '../utils/chartData';
import { formatMoney } from '../utils/format';

export function IncomeExpenseChart({ months, currency }) {
  const [showTable, setShowTable] = useState(false);
  const rows = toChartRows(months);

  return (
    <ChartCard
      title="Income versus expenses"
      isEmpty={rows.length === 0}
      testId="chart-income-expense"
    >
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
                <th scope="col" className="text-end">Income</th>
                <th scope="col" className="text-end">Expenses</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.key}>
                  <td>{row.label}</td>
                  <td className="text-end text-nowrap">{formatMoney(row.income, currency)}</td>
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

export default IncomeExpenseChart;
