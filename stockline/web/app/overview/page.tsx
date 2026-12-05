import Link from "next/link";
import { apiRequest, readSessionToken, requireAdminSession } from "../api-client";
import { WorkspaceLayout } from "../workspace-layout";
import { invoiceNumber, lkr, net, shiftedDay, today, type Invoice, type Report } from "../sales-data";
import { SalesBars } from "../reports/report-page";

const number = new Intl.NumberFormat("en-LK");
const businessDate = new Intl.DateTimeFormat("en-GB", { dateStyle: "full", timeZone: "Asia/Colombo" });

export default async function OverviewPage() {
  const token = await readSessionToken();
  const day = today();
  const [, { activeSkus, warehouseEmpty }, report, sales] = await Promise.all([
    requireAdminSession(),
    apiRequest<{ activeSkus: number; warehouseEmpty: number }>("overview", { token }),
    apiRequest<Report>(`reports?from=${shiftedDay(day, -6)}&to=${day}`, { token }),
    apiRequest<{ invoices: Invoice[] }>("sales", { token }),
  ]);
  const selected = report.rows.find(row => row.day === day);
  const total = report.rows.find(row => !row.day && !row.officerId);
  const weekday = new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", timeZone: "UTC" });
  const bars = Array.from({ length: 7 }, (_, index) => {
    const date = shiftedDay(day, index - 6);
    const record = report.rows.find(row => row.day === date);
    return { label: weekday.format(new Date(date)), value: record ? net(record) : BigInt(0) };
  });
  const metrics = [
    { label: "Net sales today", value: lkr(selected ? net(selected) : 0), detail: "After posted returns", icon: "▥" },
    { label: "Collected today", value: lkr(selected?.collected ?? 0), detail: "Receipts less refunds", icon: "▣" },
    { label: "Outstanding credit", value: lkr(total?.outstanding ?? 0), detail: "All unpaid invoice balances", icon: "▤" },
    { label: "Active SKUs", value: number.format(activeSkus), detail: `${number.format(warehouseEmpty)} out of stock at warehouse`, icon: "◇" },
  ];

  return (
    <WorkspaceLayout current="overview">
      <div className="page-heading">
        <div><h1>Overview</h1><p>Track stock, route activity and cash collections.</p></div>
        <Link className="button secondary" href="/reports">▥ Open reports</Link>
      </div>
      <div className="overview-date">
        <span className="status-badge">Live data</span>
        <span className="hint">{businessDate.format(new Date())}</span>
      </div>
      <div className="officer-metrics overview-metrics">
        {metrics.map(({ label, value, detail, icon }) => (
          <section className="card" key={label}>
            <span className="metric-icon" aria-hidden="true">{icon}</span>
            <h2>{label}</h2><strong>{value}</strong><p className="hint">{detail}</p>
          </section>
        ))}
      </div>
      <div className="transfer-header overview-panels">
        <section className="card">
          <h2>Net sales by day</h2>
          <p className="hint">Invoiced sales less posted returns · LKR</p>
          <SalesBars bars={bars} />
        </section>
        <section className="card">
          <h2>Today’s invoice mix</h2>
          <p className="hint">Gross invoice value by payment type</p>
          <dl className="transfer-summary">
            <div><dt>Cash sales</dt><dd>{lkr(selected?.cash ?? 0)}</dd></div>
            <div><dt>Credit sales</dt><dd>{lkr(selected?.credit ?? 0)}</dd></div>
            <div><dt>Returns</dt><dd>{lkr(selected?.returned ?? 0)}</dd></div>
          </dl>
        </section>
      </div>
      <section className="card transfer-items officer-table">
        <h2>Latest field sales</h2>
        <div className="table-wrap"><table>
          <thead><tr><th>Invoice</th><th>Customer / location</th><th>Salesperson</th><th>Total</th><th>Payment</th></tr></thead>
          <tbody>{sales.invoices.slice(0, 5).map(invoice => (
            <tr key={invoice.id}>
              <th scope="row"><Link href={`/sales?invoice=${invoice.id}`}>{invoiceNumber(invoice)}</Link></th>
              <td>{[invoice.shop, invoice.area].filter(Boolean).join(" · ")}</td><td>{invoice.salesperson}</td>
              <td>{lkr(invoice.total)}</td><td><span className={`status-badge${invoice.outstanding === "0" ? "" : " pending"}`}>
                {invoice.outstanding === "0" ? "Settled" : invoice.received === "0" ? "Unpaid" : "Part-paid"}
              </span></td>
            </tr>
          ))}{!sales.invoices.length && <tr><td colSpan={5}>No field invoices have been posted.</td></tr>}</tbody>
        </table></div>
        <div className="officer-table-footer"><Link className="button secondary" href="/sales">View all sales</Link></div>
      </section>
    </WorkspaceLayout>
  );
}
