"use client";

import Link from "next/link";
import { useActionState } from "react";
import { createOfficer, signIn } from "./actions";

export function SignInForm() {
  const [state, action, pending] = useActionState(signIn, { error: "" });
  return (
    <form action={action} className="login-form">
      <label>
        Login ID
        <input name="username" autoComplete="username" autoCapitalize="none" maxLength={48} required />
      </label>
      <label>
        Password
        <input name="password" type="password" autoComplete="current-password" maxLength={128} required />
      </label>
      {state.error && <p className="form-message error" role="alert">{state.error}</p>}
      <button className="primary" type="submit" disabled={pending}>
        {pending ? "Signing in…" : "Sign in"}
      </button>
    </form>
  );
}

export function OfficerForm() {
  const [state, action, pending] = useActionState(createOfficer, { error: "" });
  return (
    <form action={action}>
      <div className="card form-card">
        <h2>Officer and login details</h2>
        <div className="form-grid">
          <label>
            Full name
            <input name="displayName" autoComplete="off" maxLength={100} required />
          </label>
          <label>
            Login ID
            <input name="username" autoComplete="off" autoCapitalize="none" minLength={3} maxLength={48} required />
          </label>
          <label>
            Initial password
            <input name="password" type="password" autoComplete="new-password" minLength={12} maxLength={128} required />
            <span className="hint">Use at least 12 characters.</span>
          </label>
        </div>
        {state.error && <p className="form-message error" role="alert">{state.error}</p>}
      </div>
      <div className="form-controls">
        <Link className="secondary button" href="/officers">Cancel</Link>
        <button className="primary" type="submit" disabled={pending}>
          {pending ? "Creating account…" : "Create account"}
        </button>
      </div>
    </form>
  );
}
