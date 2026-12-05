import { redirect } from "next/navigation";
import { ApiError, getAdminSession } from "./api-client";
import { Brand } from "./brand";
import { SignInForm } from "./forms";

export default async function Home() {
  const session = await getAdminSession().catch((error: unknown) => {
    if (error instanceof ApiError && error.status >= 500) return null;
    throw error;
  });
  if (session) redirect("/overview");

  return (
    <main className="login">
      <div className="login-brand">
        <Brand />
        <div className="login-intro">
          <h2>Warehouse and<br />field sales.</h2>
          <p>Manage catalog, sales officers and stock transfers from one workspace.</p>
        </div>
        <div className="login-features">
          <span>Catalog &amp; stock</span><span>Transfers</span><span>Sales &amp; collections</span>
        </div>
        <small>Stockline Distribution</small>
      </div>
      <div className="login-panel">
        <section className="card login-card">
          <span className="login-lock" aria-hidden="true"><svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="1.5"><rect x="6" y="10" width="12" height="10" rx="2"/><path d="M9 10V7a3 3 0 0 1 6 0v3m-3 4v3"/></svg></span>
          <h1>Sign in</h1>
          <p>Enter your admin account to open the web dashboard.</p>
          <SignInForm />
        </section>
      </div>
    </main>
  );
}
