import Link from "next/link";
import { apiRequest, requireAdminSession, type Officer } from "../api-client";

const dateFormatter = new Intl.DateTimeFormat("en-LK", {
  dateStyle: "medium",
  timeZone: "Asia/Colombo",
});

export default async function OfficersPage({
  searchParams,
}: {
  searchParams: Promise<{ q?: string | string[]; created?: string | string[] }>;
}) {
  const { token } = await requireAdminSession();
  const params = await searchParams;
  const officers = await apiRequest<Officer[]>("officers", { token });
  const query = typeof params.q === "string" ? params.q.trim().slice(0, 100) : "";
  const search = query.toLowerCase();
  const visibleOfficers = officers.filter(
    ({ displayName, username }) => displayName.toLowerCase().includes(search) || username.includes(search),
  );

  return (
    <>
      <div className="page-heading">
        <div>
          <h1>Sales officers</h1>
          <p>Create and manage Field Sales sign-ins.</p>
        </div>
        <Link className="button primary" href="/officers/new">Create officer</Link>
      </div>
      {params.created === "1" && <p className="form-message success" role="status">Officer account created.</p>}
      <form className="search-form" action="/officers">
        <input type="search" name="q" defaultValue={query} maxLength={100} aria-label="Search name or login ID" placeholder="Search name or login ID" />
        <button type="submit" className="secondary">Search</button>
        {query && <Link className="button secondary" href="/officers">Clear</Link>}
      </form>
      <section className="card" aria-labelledby="accounts-title">
        <h2 id="accounts-title">Officer accounts</h2>
        {visibleOfficers.length ? (
          <div className="table-wrap">
            <table>
              <thead><tr><th scope="col">Sales officer</th><th scope="col">Login ID</th><th scope="col">Created</th></tr></thead>
              <tbody>
                {visibleOfficers.map((officer) => (
                  <tr key={officer.id}>
                    <th scope="row">{officer.displayName}</th>
                    <td>{officer.username}</td>
                    <td><time dateTime={officer.createdAt}>{dateFormatter.format(new Date(officer.createdAt))}</time></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : (
          <p className="empty">{query ? "No officers match your search." : "No officer accounts yet."}</p>
        )}
      </section>
    </>
  );
}
