import Link from "next/link";
import { apiRequest, readSessionToken, requireAdminSession } from "../api-client";
import { WorkspaceLayout } from "../workspace-layout";
import { CustomerRowActions } from "./customer-row-actions";

type Customer = {
  id: string; customerCode?: string; routeName?: string; shopName: string; ownerName: string; area: string; phone: string;
  addedBy: string; createdAt: string;
};

const postedAt = new Intl.DateTimeFormat("en-LK", { dateStyle: "medium", timeStyle: "short", timeZone: "Asia/Colombo" });

export default async function CustomersPage({ searchParams }: {
  searchParams: Promise<{ q?: string; route?: string; area?: string; officer?: string; page?: string; customer?: string }>;
}) {
  const [token, query] = await Promise.all([readSessionToken(), searchParams]);
  const text = (value?: string) => typeof value === "string" ? value.trim().slice(0, 100) : "";
  const values = { q: text(query.q), route: text(query.route), area: text(query.area), officer: text(query.officer), page: text(query.page) };
  const [, { customers, page, total }, { areas, officers, routes }] = await Promise.all([
    requireAdminSession(),
    apiRequest<{ customers: Customer[]; page: number; total: number }>(`customers?${new URLSearchParams(values)}`, { token }),
    apiRequest<{ areas: string[]; officers: { id: string; name: string }[]; routes: string[] }>("customers/options", { token }),
  ]);
  const selected = customers.find((customer) => customer.id === query.customer) ?? customers[0];
  const href = (overrides: Record<string, string>) => `/customers?${new URLSearchParams({ ...values, ...overrides })}`;

  return (
    <WorkspaceLayout current="customers">
      <div className="page-heading"><div><h1>Customers</h1><p>Find saved shops and customer details captured during field sales.</p></div></div>
      <form className="search-form" action="/customers">
        <input type="search" name="q" maxLength={100} placeholder="Search by code, shop, customer or phone" aria-label="Search by code, shop, customer or phone" defaultValue={values.q} />
        <select name="route" aria-label="Route" defaultValue={values.route}>
          <option value="">All routes</option>{routes.map((route) => <option key={route}>{route}</option>)}
        </select>
        <select name="area" aria-label="Area" defaultValue={values.area}>
          <option value="">All areas</option>{areas.map((area) => <option key={area}>{area}</option>)}
        </select>
        <select name="officer" aria-label="Sales officer" defaultValue={values.officer}>
          <option value="">All sales officers</option>{officers.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
        </select>
        <button type="submit" className="secondary">Search</button>
        {(values.q || values.route || values.area || values.officer) && <Link className="button secondary" href="/customers">Clear</Link>}
        <span className="status-badge synced-customers">Synced records</span>
      </form>
      <section className="card transfer-items officer-table">
        <h2>Saved shops</h2>
        <div className="table-wrap"><table>
          <thead><tr><th>Code</th><th>Shop</th><th>Customer / owner</th><th>Route</th><th>Area</th><th>Phone</th><th>Added by</th><th>Actions</th></tr></thead>
          <tbody>{customers.map((customer) => (
            <tr key={customer.id}>
              <td>{customer.customerCode ? `#${customer.customerCode}` : "—"}</td>
              <th scope="row"><Link className="customer-detail-link" aria-current={selected?.id === customer.id ? "true" : undefined}
                href={href({ customer: customer.id }) + "#customer-profile"}>{customer.shopName}</Link></th>
              <td>{customer.ownerName || "—"}</td><td>{customer.routeName || "—"}</td><td>{customer.area || "—"}</td>
              <td>{customer.phone}</td><td>{customer.addedBy} · Mobile</td>
              <td><CustomerRowActions customer={customer} routes={routes} /></td>
            </tr>
          ))}</tbody>
        </table></div>
        {!customers.length && <p className="empty">No shops match the selected filters.</p>}
        <div className="officer-table-footer">
          <p className="hint">{total} saved shops</p>
          <div className="catalog-links">
            {page > 1 && <Link href={href({ page: String(page - 1) })} className="button secondary">Previous</Link>}
            {page * 25 < total && <Link href={href({ page: String(page + 1) })} className="button secondary">Next</Link>}
          </div>
        </div>
      </section>
      {selected && (
        <section className="card customer-profile" id="customer-profile">
          <h2>{selected.shopName}</h2>
          <p className="hint">Customer profile</p>
          <div className="form-grid">
            <div><strong>{selected.ownerName || selected.shopName}</strong><p className="hint">{[selected.area, selected.phone].filter(Boolean).join(" · ")}</p></div>
            <div><strong>Saved from mobile</strong><p className="hint">{selected.addedBy} · {postedAt.format(new Date(selected.createdAt))}</p></div>
          </div>
        </section>
      )}
    </WorkspaceLayout>
  );
}
