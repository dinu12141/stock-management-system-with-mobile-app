"use client";

import Link from "next/link";
import { useActionState, useState, useTransition } from "react";
import { createOfficer, createRouteAction, deleteRouteAction, signIn } from "./actions";
import type { OfficerSetupOptions } from "./api-client";

export function SignInForm() {
  const [state, action, pending] = useActionState(signIn, { error: "" });
  const [showPassword, setShowPassword] = useState(false);
  return (
    <form action={action} className="login-form">
      <label>
        Login ID
        <input name="username" autoComplete="username" autoCapitalize="none" placeholder="Enter your login ID" maxLength={48} required />
      </label>
      <div className="password-field">
        <label htmlFor="admin-password">Password</label>
        <span className="password-entry">
          <input id="admin-password" name="password" type={showPassword ? "text" : "password"} autoComplete="current-password" placeholder="Enter your password" maxLength={128} required />
          <button type="button" onClick={() => setShowPassword(!showPassword)}>{showPassword ? "Hide" : "Show"}</button>
        </span>
      </div>
      {state.error && <p className="form-message error" role="alert">{state.error}</p>}
      <button className="primary" type="submit" disabled={pending}>
        {pending ? "Signing in…" : "Sign in"}
      </button>
    </form>
  );
}

export function OfficerForm({ options, admin }: { options: OfficerSetupOptions; admin: string }) {
  const [state, action, pending] = useActionState(createOfficer, { error: "" });
  const [copyMessage, setCopyMessage] = useState("");
  const [routes, setRoutes] = useState(options.routes);
  const [selectedRouteId, setSelectedRouteId] = useState("");
  const [addingRoute, setAddingRoute] = useState(false);
  const [newRouteName, setNewRouteName] = useState("");
  const [routeError, setRouteError] = useState("");
  const [routeBusy, startRouteTransition] = useTransition();
  const back = <Link className="button secondary" href="/officers">← Back to officers</Link>;
  if (state.invitation) {
    const { officer, token } = state.invitation;
    return (
      <>
        <div className="page-heading">
          <div><h1>Officer account created</h1><p>The login is ready for password setup.</p></div>
          {back}
        </div>
        <div className="transfer-header officer-confirmation">
          <section className="card">
            <h2>{officer.displayName}</h2>
            <p className="hint">Sales officer account · Created by {admin}</p>
            <span className="status-badge pending">Setup pending</span>
            <dl className="transfer-summary">
              <div><dt>Login ID</dt><dd>{officer.username}</dd></div>
              <div><dt>Assigned route</dt><dd>{officer.route}</dd></div>
            </dl>
          </section>
          <section className="card officer-permissions">
            <h2>First sign-in</h2>
            <p className="hint">Give the officer the setup link to set a password.</p>
            <h3>One-time setup link</h3>
            <p className="hint">After setup, the officer signs in to the mobile app using their login ID and new password.</p>
            <button className="primary" type="button" onClick={async () => {
              try {
                const url = new URL("/officer-setup", window.location.origin);
                url.hash = token;
                await navigator.clipboard.writeText(url.href);
                setCopyMessage("Setup link copied.");
              } catch {
                setCopyMessage("Clipboard unavailable. Try again in the original browser tab.");
              }
            }}>Copy setup link</button>
            {copyMessage && <p role="status">{copyMessage}</p>}
          </section>
        </div>
        <div className="form-controls">{back}</div>
      </>
    );
  }

  return (
    <>
      <div className="page-heading">
        <div><h1>Create sales officer</h1><p>Set up a mobile login and assign the officer’s sales route.</p></div>
        {back}
      </div>
      <div className="transfer-header officer-setup">
      <form action={action}>
      <div className="card form-card">
        <h2>Officer and login details</h2>
        <p className="hint">Required fields are marked with an asterisk.</p>
        <div className="form-grid">
          <label>
            Full name *
            <input name="displayName" autoComplete="off" maxLength={100} required />
          </label>
          <label>Work email *<input name="workEmail" type="email" maxLength={254} required /></label>
          <label>
            Login ID *
            <input name="username" autoComplete="off" autoCapitalize="none" minLength={3} maxLength={48} required />
          </label>
          <div>
            <label htmlFor="officer-route-select">Assigned route *</label>
            <div className="inline-control-row">
              <select
                id="officer-route-select"
                name="routeId"
                required
                value={selectedRouteId}
                onChange={(event) => {
                  setSelectedRouteId(event.target.value);
                  setRouteError("");
                }}
              >
                <option value="">Choose a route</option>
                {routes.map((route) => <option key={route.id} value={route.id}>{route.name}</option>)}
              </select>
              <button
                type="button"
                className="secondary icon-square-btn"
                title="Add new route"
                aria-label="Add new route"
                onClick={() => {
                  setAddingRoute((prev) => !prev);
                  setRouteError("");
                }}
              >
                ＋
              </button>
              {selectedRouteId && (
                <button
                  type="button"
                  className="secondary icon-square-btn danger-outline"
                  title="Remove selected route"
                  aria-label="Remove selected route"
                  disabled={routeBusy}
                  onClick={() => {
                    setRouteError("");
                    startRouteTransition(async () => {
                      const res = await deleteRouteAction(selectedRouteId);
                      if (res.error) {
                        setRouteError(res.error);
                      } else {
                        setRoutes((prev) => prev.filter((r) => r.id !== selectedRouteId));
                        setSelectedRouteId("");
                      }
                    });
                  }}
                >
                  ×
                </button>
              )}
            </div>
            {addingRoute && (
              <div className="inline-add-box">
                <input
                  type="text"
                  placeholder="New route name (e.g. Monaragala Town)"
                  maxLength={80}
                  value={newRouteName}
                  onChange={(e) => setNewRouteName(e.target.value)}
                />
                <button
                  type="button"
                  className="primary"
                  disabled={routeBusy || !newRouteName.trim()}
                  onClick={() => {
                    setRouteError("");
                    startRouteTransition(async () => {
                      const res = await createRouteAction(newRouteName.trim());
                      if (res.error) {
                        setRouteError(res.error);
                      } else if (res.route) {
                        const created = res.route;
                        setRoutes((prev) => [...prev, created].sort((a, b) => a.name.localeCompare(b.name)));
                        setSelectedRouteId(created.id);
                        setNewRouteName("");
                        setAddingRoute(false);
                      }
                    });
                  }}
                >
                  Add
                </button>
              </div>
            )}
            {routeError && <p className="stock-line-error">{routeError}</p>}
          </div>
          <label>Role<input readOnly value="Sales officer" /></label>
        </div>
        <div className="password-setup-note">
          <strong>Password setup</strong>
          <p className="hint">A one-time setup link is generated when the account is created. Officers can also change their password inside the mobile app.</p>
        </div>
        {!routes.length && <p className="hint">Add at least one route using ＋ to create an account.</p>}
        {state.error && <p className="form-message error" role="alert">{state.error}</p>}
      </div>
      <div className="form-controls">
        <Link className="secondary button" href="/officers">Cancel</Link>
        <button className="primary" type="submit" disabled={pending || !routes.length}>
          {pending ? "Creating account…" : "Create account"}
        </button>
      </div>
    </form>
      <section className="card officer-permissions">
        <h2>Sales officer permissions</h2>
        <p className="hint">Applies to this mobile login.</p>
        <ul>
          <li><strong>View assigned stock</strong><p className="hint">Stock transferred to this officer</p></li>
          <li><strong>Make field sales</strong><p className="hint">Invoices, receipts and collections</p></li>
          <li><strong>Register customers</strong><p className="hint">Save a shop during a new sale</p></li>
        </ul>
      </section>
      </div>
    </>
  );
}
