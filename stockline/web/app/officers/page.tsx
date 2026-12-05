import Link from "next/link";
import { apiRequest, readSessionToken, requireAdminSession, type Officer, type OfficerSetupOptions } from "../api-client";
import { DeleteOfficerButton, OfficerRouteEditor } from "./officer-row-actions";

const statusNames = { active: "Active", pending: "Setup pending", disabled: "Access disabled" };

export default async function OfficersPage({
  searchParams,
}: {
  searchParams: Promise<{ q?: string | string[]; status?: string | string[]; route?: string | string[] }>;
}) {
  const [token, params] = await Promise.all([readSessionToken(), searchParams]);
  const [, officers, setupOptions] = await Promise.all([
    requireAdminSession(),
    apiRequest<Officer[]>("officers", { token }),
    apiRequest<OfficerSetupOptions>("officers/setup-options", { token }),
  ]);
  const query = typeof params.q === "string" ? params.q.trim().slice(0, 100) : "";
  const search = query.toLowerCase();
  const routes = [...new Set(officers.flatMap(({ route }) => route ? [route] : []))].sort();
  const status = Object.keys(statusNames).find((value) => value === params.status) ?? "";
  const route = routes.find((value) => value === params.route) ?? "";
  const visibleOfficers = officers.filter(
    (officer) => (!status || officer.status === status) && (!route || officer.route === route) &&
      (officer.displayName.toLowerCase().includes(search) || officer.username.includes(search)),
  );
  const metrics = [
    { label: "Active officers", value: officers.filter((officer) => officer.status === "active").length, detail: "Can sign in to Field Sales", icon: "♧" },
    { label: "Setup pending", value: officers.filter((officer) => officer.status === "pending").length, detail: "Waiting to set a password", icon: "◈" },
    { label: "Assigned vans", value: officers.filter((officer) => officer.stockLocation).length, detail: "Field stock location linked to an officer", icon: "◇" },
  ];

  return (
    <>
      <div className="page-heading">
        <div>
          <h1>Sales officers</h1>
          <p>Create sign-ins and link each officer to the stock they can sell.</p>
        </div>
        <Link className="button primary" href="/officers/new">＋ Create officer</Link>
      </div>
      <div className="officer-metrics">
        {metrics.map(({ label, value, detail, icon }) => (
          <section className="card" key={label}><span className="metric-icon" aria-hidden="true">{icon}</span><h2>{label}</h2><strong>{value}</strong><p className="hint">{detail}</p></section>
        ))}
      </div>
      <form className="search-form" action="/officers">
        <input type="search" name="q" defaultValue={query} maxLength={100} aria-label="Search name or login ID" placeholder="Search name or login ID" />
        <select name="status" defaultValue={status} aria-label="Status">
          <option value="">All statuses</option>
          {Object.entries(statusNames).map(([value, label]) => <option value={value} key={value}>{label}</option>)}
        </select>
        <select name="route" defaultValue={route} aria-label="Route">
          <option value="">All routes</option>
          {routes.map((name) => <option key={name}>{name}</option>)}
        </select>
        <button type="submit" className="secondary">Search</button>
        {(query || status || route) && <Link className="button secondary" href="/officers">Clear</Link>}
      </form>
      <section className="card transfer-items officer-table" aria-labelledby="accounts-title">
        <h2 id="accounts-title">Officer accounts</h2>
        {visibleOfficers.length ? (
          <div className="table-wrap">
            <table>
              <thead><tr><th scope="col">Sales officer</th><th scope="col">Login ID</th><th scope="col">Route / Location</th><th scope="col">Status</th><th scope="col">Actions</th></tr></thead>
              <tbody>
                {visibleOfficers.map((officer) => (
                  <tr key={officer.id}>
                    <th scope="row">{officer.displayName}</th>
                    <td>{officer.username}</td>
                    <td><OfficerRouteEditor officerId={officer.id} currentRouteId={officer.routeId} routes={setupOptions.routes} /></td>
                    <td><span className={`status-badge ${officer.status}`}>{statusNames[officer.status]}</span></td>
                    <td><DeleteOfficerButton officerId={officer.id} displayName={officer.displayName} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : (
          <p className="empty">{officers.length ? "No officers match the selected filters." : "No officer accounts yet."}</p>
        )}
        <div className="officer-table-footer">
          <p className="hint">{visibleOfficers.length} of {officers.length} accounts</p>
          <Link className="button secondary" href="/transfers">View stock transfers</Link>
        </div>
      </section>
    </>
  );
}
