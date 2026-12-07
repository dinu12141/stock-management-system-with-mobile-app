"use client";

import { useState, useTransition } from "react";
import { updateCompanySettingsAction } from "../actions";
import type { CompanySettings } from "../sales/invoice-view-card";

export function InvoiceSettingsForm({ initial }: { initial: CompanySettings }) {
  const [companyName, setCompanyName] = useState(initial.companyName);
  const [address, setAddress] = useState(initial.address);
  const [phone, setPhone] = useState(initial.phone);
  const [saved, setSaved] = useState(false);
  const [error, setError] = useState("");
  const [pending, startTransition] = useTransition();

  return (
    <div className="transfer-header">
      <section className="card">
        <h2>Company &amp; Invoice Header</h2>
        <p className="hint">
          Set your company name, address, and phone number. Changes sync automatically to the mobile app and appear on printed Bluetooth &amp; Web invoices.
        </p>
        <div className="form-grid" style={{ marginTop: "1rem" }}>
          <label style={{ gridColumn: "1 / -1" }}>
            Company name *
            <input
              value={companyName}
              onChange={(e) => {
                setCompanyName(e.target.value);
                setSaved(false);
              }}
              placeholder="e.g. COSMO STOCK MANAGEMENT"
              maxLength={80}
              required
            />
          </label>
          <label style={{ gridColumn: "1 / -1" }}>
            Company address
            <input
              value={address}
              onChange={(e) => {
                setAddress(e.target.value);
                setSaved(false);
              }}
              placeholder="e.g. No. 45, Main Street, Monaragala"
              maxLength={140}
            />
          </label>
          <label style={{ gridColumn: "1 / -1" }}>
            Phone number
            <input
              value={phone}
              onChange={(e) => {
                setPhone(e.target.value);
                setSaved(false);
              }}
              placeholder="e.g. 077 123 4567"
              maxLength={40}
            />
          </label>
        </div>

        {error && <p className="form-message error" style={{ marginTop: "1rem" }}>{error}</p>}
        {saved && (
          <p className="form-message success" style={{ marginTop: "1rem" }}>
            Saved! Tap Refresh / Sync in the mobile app to apply immediately.
          </p>
        )}

        <div className="form-controls">
          <span className="hint">Footer is locked: Powered by Cosmo Solutions - 0717266563</span>
          <button
            type="button"
            className="primary"
            disabled={pending || !companyName.trim()}
            onClick={() => {
              setError("");
              setSaved(false);
              startTransition(async () => {
                const res = await updateCompanySettingsAction({
                  companyName: companyName.trim(),
                  address: address.trim(),
                  phone: phone.trim(),
                });
                if (res.error) setError(res.error);
                else setSaved(true);
              });
            }}
          >
            {pending ? "Saving…" : "Save invoice settings"}
          </button>
        </div>
      </section>

      <section className="card">
        <h2>Invoice Header Preview</h2>
        <p className="hint">How your header and footer appear on thermal &amp; Web invoices</p>
        <div
          style={{
            marginTop: "1rem",
            padding: "1.25rem",
            border: "1px dashed var(--border)",
            borderRadius: "0.65rem",
            textAlign: "center",
            background: "#fcfefd",
          }}
        >
          <div style={{ fontSize: "1.25rem", fontWeight: 800, color: "var(--forest)" }}>
            {companyName.trim() || "COSMO STOCK MANAGEMENT"}
          </div>
          {address.trim() && (
            <div style={{ fontSize: "0.85rem", color: "var(--muted)", marginTop: "0.25rem" }}>
              {address.trim()}
            </div>
          )}
          {phone.trim() && (
            <div style={{ fontSize: "0.85rem", color: "var(--muted)", marginTop: "0.15rem" }}>
              Tel: {phone.trim()}
            </div>
          )}
          <hr style={{ border: 0, borderTop: "1px dashed var(--border)", margin: "0.9rem 0" }} />
          <div style={{ display: "flex", justifyContent: "space-between", fontSize: "0.82rem", fontWeight: 700 }}>
            <span>Item  Qty x Price</span>
            <span>Amount</span>
          </div>
          <div style={{ textAlign: "left", marginTop: "0.5rem", fontWeight: 700, fontSize: "0.95rem" }}>
            ජෙලි 10
          </div>
          <div style={{ display: "flex", justifyContent: "space-between", fontSize: "0.85rem" }}>
            <span>2 x LKR 10.00</span>
            <span>LKR 20.00</span>
          </div>
          <hr style={{ border: 0, borderTop: "1px dashed var(--border)", margin: "0.9rem 0" }} />
          <div style={{ fontSize: "0.78rem", color: "var(--muted)" }}>
            Powered by Cosmo Solutions
          </div>
          <div style={{ fontSize: "0.78rem", color: "var(--muted)" }}>
            0717266563
          </div>
        </div>
      </section>
    </div>
  );
}
