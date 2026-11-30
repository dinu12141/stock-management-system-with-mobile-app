import { redirect } from "next/navigation";
import { ApiError, getAdminSession } from "./api-client";
import { Brand } from "./brand";
import { SignInForm } from "./forms";

export default async function Home() {
  const session = await getAdminSession().catch((error: unknown) => {
    if (error instanceof ApiError && error.status >= 500) return null;
    throw error;
  });
  if (session) redirect("/officers");

  return (
    <main className="login">
      <div className="login-brand">
        <Brand />
        <p>Warehouse and<br />field sales.</p>
      </div>
      <div className="login-panel">
        <section className="card login-card">
          <h1>Admin sign in</h1>
          <SignInForm />
        </section>
      </div>
    </main>
  );
}
