"use client";

import { useActionState } from "react";
import { completeOfficerSetup } from "../actions";

export default function OfficerSetupPage() {
  const [state, action, pending] = useActionState(
    async (_previous: { error: string; done?: boolean }, form: FormData) => {
      form.set("token", window.location.hash.slice(1));
      const result = await completeOfficerSetup(form);
      if (result.done) window.history.replaceState(null, "", "/officer-setup");
      return result;
    },
    { error: "" },
  );

  return (
    <main className="login-panel officer-password-page">
      <section className="card login-card">
        <h1>Set your password</h1>
        {state.done ? <p role="status">Password set. Open Cosmo Stock Management mobile app and sign in with your login ID.</p> : (
          <form action={action} className="login-form">
            <p className="hint">Use at least 12 characters.</p>
            <label>New password<input type="password" name="password" autoComplete="new-password" minLength={12} maxLength={128} required /></label>
            <label>Confirm password<input type="password" name="confirmation" autoComplete="new-password" minLength={12} maxLength={128} required /></label>
            {state.error && <p className="form-message error" role="alert">{state.error}</p>}
            <button type="submit" className="primary" disabled={pending}>{pending ? "Saving…" : "Set password"}</button>
          </form>
        )}
      </section>
    </main>
  );
}
