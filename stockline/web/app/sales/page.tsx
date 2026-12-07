import { randomUUID } from "node:crypto";
import Link from "next/link";
import { ApiError, apiRequest, readSessionToken, requireAdminSession, type Officer } from "../api-client";
import { invoiceNumber, lkr, type Invoice, type Receipt } from "../sales-data";
import { WorkspaceLayout } from "../workspace-layout";
import { AssignRecoveryForm, CollectionForm } from "./invoice-adjustments";
import { CompanyHeaderSettings, InvoiceViewCard, type CompanySettings } from "./invoice-view-card";

export default async function SalesPage({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const [token, params] = await Promise.all([readSessionToken(), searchParams]);
  const text = (name: string) => typeof params[name] === "string" ? params[name].slice(0, 100) : "";
  const filters = { q: text("q"), day: text("day"), officer: text("officer"), method: text("method"), area: text("area") };
  const query = (extra: Record<string, string> = {}) => new URLSearchParams({ ...filters, ...extra }).toString();
  const reference = text("invoice");
  const requestedInvoiceId = /^[0-9a-f-]{36}$/i.test(reference) ? reference : undefined;
  const [, { invoices, page, total }, officers, { areas }, company, preloadedSelected] = await Promise.all([
    requireAdminSession(),
    apiRequest<{ invoices: Invoice[]; total: number; page: number }>(`sales?${query({ page: text("page") })}`, { token }),
    apiRequest<Officer[]>("officers", { token }),
    apiRequest<{ areas: string[] }>("customers/options", { token }),
    apiRequest<CompanySettings>("settings/company", { token }).catch(() => ({ companyName: "COSMO STOCK MANAGEMENT", address: "", phone: "" })),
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
      <CompanyHeaderSettings initial={company} />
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
          <thead><tr><th>Invoice</th><th>Customer / location</th><th>Salesperson</th><th>Method</th><th>Total</th><th>Received</th><th>Balance</th><th>Action</th></tr></thead>
          <tbody>{invoices.map(invoice => (
            <tr key={invoice.id}><th scope="row"><Link href={`/sales?${query({ invoice: invoice.id, page: String(page) })}#real-invoice-view`} aria-current={invoice.id === selected?.id ? "true" : undefined}>{invoiceNumber(invoice)}</Link></th>
              <td>{[invoice.shop, invoice.area].filter(Boolean).join(" · ")}</td><td>{invoice.salesperson}</td>
              <td className="payment-method">{invoice.method}</td><td>{lkr(invoice.total)}</td><td>{lkr(invoice.received)}</td><td>{lkr(invoice.outstanding)}</td>
              <td><Link className="button secondary btn-compact" href={`/sales?${query({ invoice: invoice.id, page: String(page) })}#real-invoice-view`}>View invoice</Link></td>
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
        <InvoiceViewCard selected={selected} company={company} />
        <div className="no-print">
          <CollectionForm key={randomUUID()} invoice={selected} id={randomUUID()} />
          {selected.method === "credit" && <div style={{ marginTop: "1rem" }}>
            <AssignRecoveryForm key={selected.id + (selected.recoveryOfficerId ?? "")} invoice={selected} officers={officers} />
          </div>}
        </div>
      </div>}
    </WorkspaceLayout>
  );
}
