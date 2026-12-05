"use client";

import { useActionState, useState } from "react";
import { assignCreditRecovery, postInvoiceAdjustment } from "../actions";
import type { Officer } from "../api-client";
import { invoiceNumber, lkr, today, type Receipt } from "../sales-data";

export function CollectionForm({ invoice, id }: { invoice: Receipt; id: string }) {
  const [state, action, pending] = useActionState(postInvoiceAdjustment, { error: "" });
  return (
    <section className="card">
      <h2>Record collection</h2>
      <p className="hint">Apply a later payment to this credit invoice.</p>
      {invoice.method === "credit" && BigInt(invoice.outstanding) > BigInt(0) ? (
        <form action={action} className="adjustment-form">
          <input type="hidden" name="invoice" value={invoice.id} /><input type="hidden" name="id" value={id} /><input type="hidden" name="kind" value="collections" />
          <label>Amount received (LKR)<input name="amount" type="number" required min="0.01" max={Number(invoice.outstanding) / 100} step="0.01" /></label>
          <label>Collection date<input name="collectedDate" type="date" required defaultValue={today()} /></label>
          <label>Payment method<select name="method"><option value="cash">Cash</option><option value="bank">Bank transfer</option></select></label>
          {state.error && <p role="alert" className="form-message error">{state.error}</p>}
          <button className="primary" type="submit" disabled={pending}>Save collection</button>
        </form>
      ) : <p className="empty">This invoice has no outstanding credit.</p>}
    </section>
  );
}

export function AssignRecoveryForm({ invoice, officers }: { invoice: Receipt; officers: Officer[] }) {
  const [state, action, pending] = useActionState(assignCreditRecovery, { error: "" });
  const activeOfficers = officers.filter((o) => o.status === "active");
  return (
    <section className="card">
      <h2>Credit recovery assignment</h2>
      <p className="hint">Transfer this credit bill to any active sales officer for collection on their mobile app.</p>
      {invoice.method === "credit" && BigInt(invoice.outstanding) > BigInt(0) ? (
        <form action={action} className="adjustment-form">
          <input type="hidden" name="invoice" value={invoice.id} />
          <label>
            Assigned recovery officer
            <select name="officerId" defaultValue={invoice.recoveryOfficerId ?? invoice.officerId ?? ""}>
              {activeOfficers.map((officer) => (
                <option key={officer.id} value={officer.id}>
                  {officer.displayName}{officer.route ? ` · ${officer.route}` : ""}
                </option>
              ))}
            </select>
          </label>
          {state.error && <p role="alert" className="form-message error">{state.error}</p>}
          <button className="secondary" type="submit" disabled={pending || activeOfficers.length === 0}>
            {pending ? "Transferring…" : "Transfer credit recovery"}
          </button>
        </form>
      ) : <p className="empty">Only credit invoices with an outstanding balance can be transferred.</p>}
    </section>
  );
}

export function ReturnForm({ invoice, id }: { invoice: Receipt; id: string }) {
  const [state, action, pending] = useActionState(postInvoiceAdjustment, { error: "" });
  const [quantities, setQuantities] = useState<Record<string, string>>({});
  const [conditions, setConditions] = useState<Record<string, string>>({});
  const amount = invoice.lines.reduce((sum, line) => sum + (Number(quantities[line.sku]) || 0) * line.priceCents, 0);
  const outstanding = Number(invoice.outstanding);
  const refund = Math.max(0, amount - outstanding);
  return (
    <form action={action} className="transfer-form">
      <input type="hidden" name="invoice" value={invoice.id} /><input type="hidden" name="id" value={id} /><input type="hidden" name="kind" value="returns" />
      <div className="transfer-header">
        <section className="card">
          <h2>New return</h2><p className="hint">Remaining quantities are checked against the selected invoice.</p>
          <div className="form-grid">
            <label>Original invoice<input readOnly value={`${invoiceNumber(invoice)} · ${invoice.shop}`} /></label>
            <label>Received into<input readOnly value={invoice.location ?? invoice.locationId} /></label>
          </div>
          <label className="return-note">Reason / note<input name="note" maxLength={250} /></label>
        </section>
        <section className="card"><h2>Return summary</h2><p className="hint">Sellable and damaged stock use separate balances.</p>
          <dl className="transfer-summary">
            <div><dt>Return value</dt><dd>{lkr(amount)}</dd></div>
            <div><dt>Credit applied</dt><dd>{lkr(Math.min(amount, outstanding))}</dd></div>
            <div><dt>Refund</dt><dd>{lkr(refund)}</dd></div>
            <div><dt>Outstanding after return</dt><dd>{lkr(Math.max(0, outstanding - amount))}</dd></div>
          </dl>
        </section>
      </div>
      <section className="card transfer-items">
        <h2>Products to return</h2>
        <div className="table-wrap"><table>
          <thead><tr><th>Product</th><th>Sold</th><th>Return quantity (pcs)</th><th>Condition</th><th>Stock destination</th></tr></thead>
          <tbody>{invoice.lines.map(line => {
            const remaining = line.quantity - Number(line.returned);
            return (
              <tr key={line.sku}>
                <th scope="row">{line.name}<input name="sku" type="hidden" value={line.sku} /></th>
                <td>{line.quantity} pcs <span className="hint">({remaining} returnable)</span></td>
                <td><input name="quantity" type="number" min={0} max={remaining} aria-label={`Return quantity for ${line.name}`}
                  value={quantities[line.sku] ?? "0"} onChange={event => setQuantities({ ...quantities, [line.sku]: event.target.value })} /></td>
                <td><select name="condition" aria-label={`Condition for ${line.name}`} value={conditions[line.sku] ?? "sellable"}
                  onChange={event => setConditions({ ...conditions, [line.sku]: event.target.value })}>
                  <option value="sellable">Sellable</option><option value="damaged">Damaged</option>
                </select></td>
                <td>{invoice.location ?? invoice.locationId} · {conditions[line.sku] === "damaged" ? "Quarantine" : "Available"}</td>
              </tr>
            );
          })}</tbody>
        </table></div>
      </section>
      {state.error && <p role="alert" className="form-message error">{state.error}</p>}
      <div className="transfer-submit"><button className="primary" type="submit" disabled={pending || amount <= 0}>Post return</button></div>
      <p className="return-warning">Damaged stock stays out of sales. Select Damaged to route it to quarantine.</p>
    </form>
  );
}
