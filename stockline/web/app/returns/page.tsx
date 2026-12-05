import { randomUUID } from "node:crypto";
import Link from "next/link";
import { ApiError, apiRequest, readSessionToken, requireAdminSession } from "../api-client";
import { invoiceNumber, type Invoice, type Receipt } from "../sales-data";
import { ReturnForm } from "../sales/invoice-adjustments";
import { WorkspaceLayout } from "../workspace-layout";

export default async function ReturnsPage({ searchParams }: { searchParams: Promise<{ q?: string; invoice?: string }> }) {
  const [token, { q, invoice }] = await Promise.all([readSessionToken(), searchParams]);
  const search = typeof q === "string" ? q.trim().slice(0, 100) : "";
  const isSelectedInvoice = typeof invoice === "string" && /^[0-9a-f-]{36}$/i.test(invoice);
  const [, selected, matching] = await Promise.all([
    requireAdminSession(),
    isSelectedInvoice
      ? apiRequest<Receipt>(`sales/${invoice}`, { token }).catch(error => {
          if (error instanceof ApiError && [400, 404].includes(error.status)) return null;
          throw error;
        })
      : Promise.resolve(null),
    !isSelectedInvoice
      ? apiRequest<{ invoices: Invoice[] }>(`sales?${new URLSearchParams({ q: search })}`, { token })
      : Promise.resolve(null),
  ]);
  const id = randomUUID();
  return (
    <WorkspaceLayout current="returns">
      <div className="page-heading"><div><h1>Returns</h1><p>Link returned products to the original invoice and record their condition.</p></div>
        <Link className="button secondary" href={selected ? `/sales?invoice=${selected.id}` : "/sales"}>← Back to sales</Link></div>
      {selected ? <ReturnForm key={id} invoice={selected} id={id} /> : <section className="card">
        <h2>Find the original invoice</h2>
        <form action="/returns" className="search-form return-note">
          <input name="q" aria-label="Invoice, shop or route" placeholder="Invoice, shop or route" defaultValue={search} maxLength={100} />
          <button className="secondary" type="submit">Search</button>
        </form>
        {matching?.invoices.length ? <ul className="invoice-results">{matching.invoices.map(item =>
          <li key={item.id}><Link href={`/returns?invoice=${item.id}`}>{invoiceNumber(item)} · {item.shop}</Link></li>)}</ul>
          : <p className="empty">No invoices found.</p>}
      </section>}
    </WorkspaceLayout>
  );
}
