import { randomUUID } from "node:crypto";
import Link from "next/link";
import { ApiError, apiRequest, readSessionToken, requireAdminSession, type Officer } from "../api-client";
import { dateTime, invoiceNumber, lkr, type Invoice, type Receipt } from "../sales-data";
import { WorkspaceLayout } from "../workspace-layout";
import { AssignRecoveryForm, CollectionForm } from "./invoice-adjustments";

export default async function SalesPage({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const [token, params] = await Promise.all([readSessionToken(), searchParams]);
  const text = (name: string) => typeof params[name] === "string" ? params[name].slice(0, 100) : "";
  const filters = { q: text("q"), day: text("day"), officer: text("officer"), method: text("method"), area: text("area") };
  const query = (extra: Record<string, string> = {}) => new URLSearchParams({ ...filters, ...extra }).toString();
  const reference = text("invoice");
  const requestedInvoiceId = /^[0-9a-f-]{36}$/i.test(reference) ? reference : undefined;
  const [, { invoices, page, total }, officers, { areas }, preloadedSelected] = await Promise.all([
    requireAdminSession(),
    apiRequest<{ invoices: Invoice[]; total: number; page: number }>(`sales?${query({ page: text("page") })}`, { token }),
    apiRequest<Officer[]>("officers", { token }),
    apiRequest<{ areas: string[] }>("customers/options", { token }),
    requestedInvoiceId
      ? apiRequest<Receipt>(`sales/${requestedInvoiceId}`, { token }).catch(error => {
          if (error instanceof ApiError && [400, 404].includes(error.status)) return null;
          throw error;
        })
      : Promise.resolve(null),
  ]);
  const selected = requestedInvoiceId
    ? preloadedSelected
    : invoices[0]?.id
      ? await apiRequest<Receipt>(`sales/${invoices[0].id}`, { token }).catch(error => {
          if (error instanceof ApiError && [400, 404].includes(error.status)) return null;
          throw error;
        })
      : null;
  return (
    <WorkspaceLayout current="sales">
      <div className="page-heading">
        <div><h1>Sales &amp; collections</h1><p>Check each bill, shop location, salesperson and payment balance.</p></div>
        <a className="button secondary" href={`/sales/export?${query()}`}>↓ Export sales</a>
      </div>
      {selected && (params.posted === "returns" || params.posted === "collections" || params.posted === "recovery") &&
        <p role="status" className="form-message success">
          {params.posted === "returns" ? "Return posted." : params.posted === "recovery" ? "Credit recovery assigned." : "Collection saved."}
        </p>}
      <form className="search-form" action="/sales">
        <input name="q" type="search" aria-label="Invoice, shop or route" placeholder="Invoice, shop or route" defaultValue={filters.q} maxLength={100} />
        <input type="date" name="day" aria-label="Sale date" defaultValue={filters.day} />
        <select name="officer" aria-label="Salesperson" defaultValue={filters.officer}><option value="">All salespeople</option>
          {officers.map(officer => <option key={officer.id} value={officer.id}>{officer.displayName}</option>)}
        </select>
        <select name="method" aria-label="Payment type" defaultValue={filters.method}><option value="">All payment types</option><option value="cash">Cash</option><option value="credit">Credit</option></select>
        <select name="area" aria-label="Shop location" defaultValue={filters.area}><option value="">All shop locations</option>{areas.map(area => <option key={area}>{area}</option>)}</select>
        <button className="secondary" type="submit">Search</button>
      </form>
      <section className="card transfer-items officer-table">
        <h2>Invoices</h2>
        <div className="table-wrap"><table>
          <thead><tr><th>Invoice</th><th>Customer / location</th><th>Salesperson</th><th>Method</th><th>Received</th><th>Balance</th></tr></thead>
          <tbody>{invoices.map(invoice => (
            <tr key={invoice.id}><th scope="row"><Link href={`/sales?${query({ invoice: invoice.id, page: String(page) })}`} aria-current={invoice.id === selected?.id ? "true" : undefined}>{invoiceNumber(invoice)}</Link></th>
              <td>{[invoice.shop, invoice.area].filter(Boolean).join(" · ")}</td><td>{invoice.salesperson}</td>
              <td className="payment-method">{invoice.method}</td><td>{lkr(invoice.received)}</td><td>{lkr(invoice.outstanding)}</td>
            </tr>
          ))}</tbody>
        </table></div>
        {!invoices.length && <p className="empty">No posted invoices match the selected filters.</p>}
        {(page > 1 || page * 25 < total) && <div className="officer-table-footer">
          {page > 1 && <Link className="button secondary" href={`/sales?${query({ page: String(page - 1) })}`}>Previous</Link>}
          {page * 25 < total && <Link className="button secondary" href={`/sales?${query({ page: String(page + 1) })}`}>Next</Link>}
        </div>}
      </section>
      {selected && <div className="transfer-header sales-details">
        <section className="card">
          <h2>{invoiceNumber(selected)} · {selected.shop}</h2>
          <p className="hint">{dateTime.format(new Date(selected.postedAt))} · {selected.salesperson} · {selected.location}</p>
          <dl className="transfer-summary">
            <div><dt>Shop location</dt><dd>{[selected.area, selected.route].filter(Boolean).join(" · ") || "—"}</dd></div>
            {selected.method === "credit" && <div><dt>Recovery officer</dt><dd>{selected.recoverySalesperson ?? selected.salesperson}</dd></div>}
            <div><dt>Sale total</dt><dd>{lkr(selected.total)}</dd></div>
            <div><dt>{selected.method === "cash" ? "Paid at sale" : "Down payment"}</dt><dd>{lkr(selected.downPayment)}</dd></div>
            <div><dt>Later collections</dt><dd>{lkr(BigInt(selected.received) - BigInt(selected.downPayment))}</dd></div>
            {BigInt(selected.returned) > BigInt(0) && <div><dt>Returns / refund</dt><dd>{lkr(selected.returned)} / {lkr(selected.refunded)}</dd></div>}
            <div><dt>Outstanding</dt><dd>{lkr(selected.outstanding)}</dd></div>
          </dl>
          {Boolean(selected.payments?.length) && (
            <div style={{ marginTop: "1rem" }}>
              <h3 style={{ fontSize: "0.95rem", marginBottom: "0.4rem" }}>Payment &amp; collection dates</h3>
              <dl className="transfer-summary">
                {selected.payments!.map((payment) => (
                  <div key={payment.id}>
                    <dt>
                      {dateTime.format(new Date(payment.collectedAt))} · {payment.initial ? "At sale" : "Collection"} ({payment.method})
                      {payment.collectedBy ? ` · ${payment.collectedBy}` : ""}
                    </dt>
                    <dd>{lkr(payment.amount)}</dd>
                  </div>
                ))}
              </dl>
            </div>
          )}
          <div className="form-controls">
            <span className={`status-badge${BigInt(selected.outstanding) > BigInt(0) ? " pending" : ""}`}>{BigInt(selected.outstanding) === BigInt(0) ? "Settled" : BigInt(selected.received) > BigInt(0) ? "Part-paid" : "Unpaid"}</span>
            <Link className="button secondary" href={`/returns?invoice=${selected.id}`}>↶ Open returns</Link>
          </div>
        </section>
        <div>
          <CollectionForm key={randomUUID()} invoice={selected} id={randomUUID()} />
          {selected.method === "credit" && <div style={{ marginTop: "1rem" }}>
            <AssignRecoveryForm key={selected.id + (selected.recoveryOfficerId ?? "")} invoice={selected} officers={officers} />
          </div>}
        </div>
      </div>}
    </WorkspaceLayout>
  );
}
