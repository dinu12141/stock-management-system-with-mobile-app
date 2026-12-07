"use client";

import Link from "next/link";
import { useState, useTransition } from "react";
import { updateCompanySettingsAction } from "../actions";
import { dateTime, invoiceNumber, lkr, type Receipt } from "../sales-data";

export type CompanySettings = {
  companyName: string;
  address: string;
  phone: string;
};

export function CompanyHeaderSettings({ initial }: { initial: CompanySettings }) {
  const [open, setOpen] = useState(false);
  const [companyName, setCompanyName] = useState(initial.companyName);
  const [address, setAddress] = useState(initial.address);
  const [phone, setPhone] = useState(initial.phone);
  const [saved, setSaved] = useState(false);
  const [error, setError] = useState("");
  const [pending, startTransition] = useTransition();

  return (
    <div className="no-print" style={{ marginBottom: "1rem" }}>
      <button
        type="button"
        className="secondary btn-compact"
        onClick={() => {
          setOpen((v) => !v);
          setSaved(false);
          setError("");
        }}
      >
        {open ? "Close invoice header settings" : "⚙ Invoice header (Company / Address / Phone)"}
      </button>

      {open && (
        <section className="card inline-edit-panel">
          <h3>Invoice Header Details</h3>
          <p className="hint">Updates company name, address and phone printed on both Web &amp; Mobile Bluetooth invoices.</p>
          <div className="form-grid">
            <label>
              Company name *
              <input value={companyName} onChange={(e) => setCompanyName(e.target.value)} maxLength={80} />
            </label>
            <label>
              Phone number
              <input value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="e.g. 077 123 4567" maxLength={40} />
            </label>
            <label style={{ gridColumn: "1 / -1" }}>
              Address
              <input value={address} onChange={(e) => setAddress(e.target.value)} placeholder="e.g. No. 45, Main Street, Monaragala" maxLength={140} />
            </label>
          </div>
          {error && <p className="stock-line-error">{error}</p>}
          {saved && <p className="form-message success">Invoice header saved. Mobile app will receive it on next sync.</p>}
          <div className="form-controls">
            <button type="button" className="secondary btn-compact" onClick={() => setOpen(false)}>Close</button>
            <button
              type="button"
              className="primary btn-compact"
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
              {pending ? "Saving…" : "Save header"}
            </button>
          </div>
        </section>
      )}
    </div>
  );
}

export function InvoiceViewCard({ selected, company }: { selected: Receipt; company: CompanySettings }) {
  const laterCollections = BigInt(selected.received) - BigInt(selected.downPayment);
  const outstanding = BigInt(selected.outstanding);
  const statusLabel =
    outstanding === BigInt(0)
      ? "Settled"
      : BigInt(selected.received) > BigInt(0)
        ? "Part-paid"
        : "Unpaid";

  return (
    <section className="card real-invoice-card" id="real-invoice-view">
      <div className="invoice-receipt-header">
        <div>
          <p className="invoice-brand-kicker" style={{ fontSize: "1.05rem" }}>{company.companyName || "COSMO STOCK MANAGEMENT"}</p>
          {(company.address || company.phone) && (
            <p className="hint" style={{ marginBottom: "0.4rem" }}>
              {[company.address, company.phone ? `Tel: ${company.phone}` : ""].filter(Boolean).join(" · ")}
            </p>
          )}
          <h2>{invoiceNumber(selected)}</h2>
          <p className="hint">
            {dateTime.format(new Date(selected.occurredAt || selected.postedAt))}
          </p>
        </div>
        <div className="invoice-header-actions">
          <span className={`status-badge${outstanding > BigInt(0) ? " pending" : ""}`}>
            {statusLabel}
          </span>
          <button
            type="button"
            className="secondary btn-compact no-print"
            onClick={() => window.print()}
          >
            ⎙ Print invoice
          </button>
        </div>
      </div>

      <dl className="transfer-summary">
        <div><dt>Customer / Shop</dt><dd>{selected.shop}</dd></div>
        <div><dt>Area / Route</dt><dd>{[selected.area, selected.route].filter(Boolean).join(" · ") || "—"}</dd></div>
        <div><dt>Salesperson</dt><dd>{selected.salesperson}</dd></div>
        {selected.method === "credit" && (
          <div><dt>Recovery officer</dt><dd>{selected.recoverySalesperson ?? selected.salesperson}</dd></div>
        )}
        <div><dt>Payment type</dt><dd className="payment-method">{selected.method}</dd></div>
      </dl>

      <div className="invoice-lines-section">
        <h3>Items sold</h3>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Item</th>
                <th>Qty</th>
                <th>Price</th>
                <th>Amount</th>
              </tr>
            </thead>
            <tbody>
              {(selected.lines ?? []).map((line) => {
                const lineTotal = BigInt(line.quantity) * BigInt(line.priceCents);
                return (
                  <tr key={line.sku}>
                    <th scope="row">
                      <div>{line.name}</div>
                      <small className="hint">{line.sku}{Number(line.returned) > 0 ? ` · Returned: ${line.returned}` : ""}</small>
                    </th>
                    <td>{line.quantity}</td>
                    <td>{lkr(line.priceCents)}</td>
                    <td>{lkr(lineTotal)}</td>
                  </tr>
                );
              })}
              {!selected.lines?.length && (
                <tr><td colSpan={4} className="empty">No line items recorded.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      <dl className="transfer-summary invoice-totals-box">
        <div><dt>Invoice total</dt><dd>{lkr(selected.total)}</dd></div>
        <div><dt>{selected.method === "cash" ? "Paid at sale" : "Down payment"}</dt><dd>{lkr(selected.downPayment)}</dd></div>
        {laterCollections > BigInt(0) && (
          <div><dt>Later collections</dt><dd>{lkr(laterCollections)}</dd></div>
        )}
        {BigInt(selected.returned) > BigInt(0) && (
          <div><dt>Returns / refund</dt><dd>{lkr(selected.returned)} / {lkr(selected.refunded)}</dd></div>
        )}
        <div><dt><strong>Balance due</strong></dt><dd><strong>{lkr(selected.outstanding)}</strong></dd></div>
      </dl>

      {Boolean(selected.payments?.length) && (
        <div className="invoice-lines-section">
          <h3>Payment &amp; collection dates</h3>
          <dl className="transfer-summary">
            {selected.payments!.map((payment) => (
              <div key={payment.id}>
                <dt>
                  {dateTime.format(new Date(payment.collectedAt))} · {payment.initial ? "At sale" : "Collection"} ({payment.method})
                  {payment.collectedBy ? ` · ${payment.collectedBy}` : ""}
                </dt>
                <dd>{lkr(payment.amount)}</dd>
              </div>
            ))}
          </dl>
        </div>
      )}

      <div className="form-controls">
        <span className="hint">Powered by Cosmo Solutions - 0717266563</span>
        <Link className="button secondary no-print" href={`/returns?invoice=${selected.id}`}>↶ Open returns</Link>
      </div>
    </section>
  );
}
