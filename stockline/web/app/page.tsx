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
        <small>Cosmo Stock Management · COSMOSL</small>
      </div>
      <div className="login-panel">
        <section className="card login-card">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/cosmo-logo.png" alt="COSMOSL" width={84} height={84} className="login-brand-logo" />
          <h1>Sign in</h1>
          <p>Enter your admin account to open the web dashboard.</p>
          <SignInForm />
        </section>
      </div>
    </main>
  );
}
