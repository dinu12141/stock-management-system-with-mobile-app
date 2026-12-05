import Link from "next/link";
import { apiRequest, readSessionToken, requireAdminSession } from "../api-client";
import { displayDay, lkr, net, shiftedDay, type Report, type ReportRow } from "../sales-data";
import { WorkspaceLayout } from "../workspace-layout";
import { reportFilters, type ReportMode, type ReportParams } from "./report-data";

const pages = { monthly: "/reports", daily: "/reports/daily", salespeople: "/reports/salespeople" };
const titles = { monthly: "Sales reports", daily: "Daily sales report", salespeople: "Sales by salesperson" };
const monthLabel = new Intl.DateTimeFormat("en-GB", { month: "short", timeZone: "UTC" });

export function SalesBars({ bars }: { bars: { label: string; value: bigint }[] }) {
  const scale = Math.max(1, ...bars.map(({ value }) => Math.abs(Number(value))));
  return bars.some(({ value }) => value !== BigInt(0)) ? (
    <div className="sales-bars" role="list" aria-label="Net sales">
      {bars.map(({ label, value }, index) => (
        <div role="listitem" key={label} className="sales-bar" title={`${label}: ${lkr(value)}`} aria-label={`${label}: ${lkr(value)}`}>
          <span className="sales-bar-track"><span className={`${index === bars.length - 1 ? "current " : ""}${value < BigInt(0) ? "negative" : ""}`}
            style={{ height: `${Math.abs(Number(value)) / scale * 100}%` }} /></span>
          <small>{label}</small>
        </div>
      ))}
    </div>
  ) : <div className="overview-empty">No sales activity in this period.</div>;
}

function SalespeopleTable({ rows, heading }: { rows: ReportRow[]; heading: string }) {
  return (
    <section className="card transfer-items officer-table">
      <h2>{heading}</h2>
      <div className="table-wrap"><table>
        <thead><tr><th>Salesperson</th><th>Route</th><th>Invoices</th><th>Net sales</th><th>Collected</th><th>Returns</th></tr></thead>
        <tbody>{rows.map(row => <tr key={row.officerId}>
          <th scope="row">{row.salesperson}</th><td>{row.route || "—"}</td><td>{row.invoices}</td>
          <td>{lkr(net(row))}</td><td>{lkr(row.collected)}</td><td>{lkr(row.returned)}</td>
        </tr>)}</tbody>
      </table></div>
      {!rows.length && <p className="empty">No salespeople match this period and filter.</p>}
    </section>
  );
}

export async function ReportPage({ mode, searchParams }: { mode: ReportMode; searchParams: Promise<ReportParams> }) {
  const [token, resolvedParams] = await Promise.all([readSessionToken(), searchParams]);
  const filters = reportFilters(mode, resolvedParams);
  const query = new URLSearchParams({ from: filters.from, to: filters.to, route: filters.route });
  const historyStart = new Date(filters.month + "-01");
  historyStart.setUTCMonth(historyStart.getUTCMonth() - 5);
  const [, report, history] = await Promise.all([
    requireAdminSession(),
    apiRequest<Report>(`reports?${query}`, { token }),
    mode === "monthly" ? apiRequest<Report>(`reports?${new URLSearchParams({ ...Object.fromEntries(query), from: historyStart.toISOString().slice(0, 10) })}`, { token }) : null,
  ]);
  const total = report.rows.find(row => !row.day && !row.officerId);
  const dates = report.rows.filter(row => row.day);
  const numberOfDays = Math.min(31, Math.round((Date.parse(filters.to) - Date.parse(filters.from)) / 86400000) + 1);
  const dailyBars = Array.from({ length: numberOfDays }, (_, index) => {
    const day = shiftedDay(filters.to, index - numberOfDays + 1);
    const row = dates.find(item => item.day === day);
    return { label: displayDay.format(new Date(day)), value: row ? net(row) : BigInt(0) };
  });
  const officers = report.rows.filter(row => row.officerId && (row.invoices !== "0" || row.collected !== "0" || row.returned !== "0"))
    .filter(row => row.salesperson?.toLowerCase().includes(filters.q.toLowerCase()))
    .sort((a,b) => net(a) === net(b) ? (a.salesperson ?? "").localeCompare(b.salesperson ?? "") : net(a) > net(b) ? -1 : 1);
  const monthlyBars = Array.from({ length: 6 }, (_, index) => {
    const day = new Date(historyStart);
    day.setUTCMonth(day.getUTCMonth() + index);
    const month = day.toISOString().slice(0, 7);
    return {
      label: monthLabel.format(day),
      value: history?.rows.filter(row => row.day?.startsWith(month)).reduce((sum, row) => sum + net(row), BigInt(0)) ?? BigInt(0),
    };
  });
  return (
    <WorkspaceLayout current="reports">
      <div className="page-heading">
        <div><h1>{titles[mode]}</h1><p>Review net sales, collections and returns for the selected period.</p></div>
        {mode === "salespeople" ? <Link className="button secondary" href="/reports">← Sales reports</Link>
          : <a className="button secondary" href={`/reports/export?${query}`}>↓ Export CSV</a>}
      </div>
      <div className="report-controls">
        <nav aria-label="Report view">{(["daily", "monthly", "salespeople"] as const).map(tab => (
          <Link key={tab} aria-current={tab === mode ? "page" : undefined} className={`button ${tab === mode ? "primary" : "secondary"}`}
            href={`${pages[tab]}?${new URLSearchParams({ route: filters.route, month: filters.month })}`}>{tab === "daily" ? "Daily" : tab === "monthly" ? "Monthly" : "By salesperson"}</Link>
        ))}</nav>
        <form className="search-form" action={pages[mode]}>
          {mode === "salespeople" && <input aria-label="Search salesperson" placeholder="Search salesperson" name="q" defaultValue={filters.q} />}
          {mode === "daily" ? <>
            <input type="date" name="from" aria-label="Start date" defaultValue={filters.from} />
            <input type="date" name="to" aria-label="End date" defaultValue={filters.to} />
          </> : <input type="month" aria-label="Report month" name="month" defaultValue={filters.month} />}
          <select name="route" aria-label="Route" defaultValue={filters.route}>
            <option value="">All routes</option>{report.routes.map(route => <option key={route}>{route}</option>)}
          </select>
          <button type="submit" className="secondary">Apply</button>
        </form>
      </div>
      {mode === "daily" && !filters.validRange && <p className="form-message error" role="alert">Select a period of up to one year.</p>}
      {mode === "monthly" && <>
        <div className="officer-metrics overview-metrics">
          {[
            ["Net sales", lkr(total ? net(total) : 0), "Gross sales less returns"],
            ["Cash collected", lkr(total?.collected ?? 0), "Receipts less refunds"],
            ["Outstanding", lkr(total?.outstanding ?? 0), "Unpaid at period end"],
            ["Posted invoices", total?.invoices ?? "0", "Invoices in the selected month"],
          ].map(([label, value, detail]) => <section key={label} className="card"><h2>{label}</h2><strong>{value}</strong><p className="hint">{detail}</p></section>)}
        </div>
        <div className="transfer-header overview-panels">
          <section className="card"><h2>Net sales by month</h2><p className="hint">Invoiced sales less posted returns · LKR</p><SalesBars bars={monthlyBars} /></section>
          <section className="card"><h2>Sales breakdown</h2><dl className="transfer-summary">
            <div><dt>Gross invoice value</dt><dd>{lkr(total?.gross ?? 0)}</dd></div><div><dt>Posted returns</dt><dd>{lkr(total?.returned ?? 0)}</dd></div>
            <div><dt>Net invoice value</dt><dd>{lkr(total ? net(total) : 0)}</dd></div><div><dt>Cash collected</dt><dd>{lkr(total?.collected ?? 0)}</dd></div>
          </dl></section>
        </div>
        <SalespeopleTable rows={officers.slice(0, 5)} heading="Top salespeople" />
      </>}
      {mode === "daily" && <>
        <section className="card overview-panels"><h2>Net sales by day</h2><p className="hint">Invoiced sales less posted returns · LKR</p>
          <SalesBars bars={dailyBars} />
        </section>
        <section className="card transfer-items officer-table"><h2>Daily totals</h2>
          <div className="table-wrap"><table>
            <thead><tr><th>Date</th><th>Invoices</th><th>Gross sales</th><th>Returns</th><th>Net sales</th><th>Collected</th></tr></thead>
            <tbody>{dates.map(row => <tr key={row.day}><th scope="row">{displayDay.format(new Date(row.day!))}</th>
              <td>{row.invoices}</td><td>{lkr(row.gross)}</td><td>{lkr(row.returned)}</td><td>{lkr(net(row))}</td><td>{lkr(row.collected)}</td></tr>)}</tbody>
          </table></div>
          {!dates.length && <p className="empty">No sales activity in this period.</p>}
        </section>
      </>}
      {mode === "salespeople" && <SalespeopleTable rows={officers} heading="Salesperson performance" />}
    </WorkspaceLayout>
  );
}
