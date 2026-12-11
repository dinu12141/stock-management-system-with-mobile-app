"use client";

import { useState, useTransition } from "react";
import { useRouter } from "next/navigation";
import { deleteCustomerAction, updateCustomerAction } from "../actions";

export type EditableCustomer = {
  id: string;
  customerCode?: string;
  routeName?: string;
  shopName: string;
  ownerName: string;
  area: string;
  phone: string;
};

export function CustomerRowActions({ customer, routes }: { customer: EditableCustomer; routes: string[] }) {
  const router = useRouter();
  const [editing, setEditing] = useState(false);
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [customerCode, setCustomerCode] = useState(customer.customerCode ?? "");
  const [routeName, setRouteName] = useState(customer.routeName ?? "");
  const [shopName, setShopName] = useState(customer.shopName);
  const [ownerName, setOwnerName] = useState(customer.ownerName);
  const [area, setArea] = useState(customer.area);
  const [phone, setPhone] = useState(customer.phone);
  const [error, setError] = useState("");
  const [pending, startTransition] = useTransition();

  return (
    <div className="product-actions-cell">
      <div className="form-controls">
        <button
          type="button"
          className="secondary btn-compact"
          disabled={pending}
          onClick={() => {
            setEditing((v) => !v);
            setConfirmingDelete(false);
            setError("");
          }}
        >
          {editing ? "Close" : "Edit"}
        </button>
        {!confirmingDelete ? (
          <button
            type="button"
            className="danger btn-compact"
            disabled={pending}
            onClick={() => {
              setConfirmingDelete(true);
              setEditing(false);
              setError("");
            }}
          >
            Delete
          </button>
        ) : (
          <>
            <button
              type="button"
              className="danger btn-compact"
              disabled={pending}
              onClick={() => {
                setError("");
                startTransition(async () => {
                  const res = await deleteCustomerAction(customer.id);
                  if (res.error) setError(res.error);
                  else {
                    setConfirmingDelete(false);
                    router.refresh();
                  }
                });
              }}
            >
              {pending ? "Deleting…" : "Confirm"}
            </button>
            <button
              type="button"
              className="secondary btn-compact"
              disabled={pending}
              onClick={() => {
                setConfirmingDelete(false);
                setError("");
              }}
            >
              Cancel
            </button>
          </>
        )}
      </div>
      {!editing && error && <p className="stock-line-error">{error}</p>}

      {editing && (
        <div className="card inline-edit-panel">
          <div className="form-grid">
            <label>
              Customer No. / Code
              <input value={customerCode} onChange={(e) => setCustomerCode(e.target.value)} placeholder="e.g. 101" maxLength={40} />
            </label>
            <label>
              Shop name *
              <input value={shopName} onChange={(e) => setShopName(e.target.value)} maxLength={100} required />
            </label>
            <label>
              Owner / Customer name
              <input value={ownerName} onChange={(e) => setOwnerName(e.target.value)} maxLength={100} />
            </label>
            <label>
              Route
              <select value={routeName} onChange={(e) => setRouteName(e.target.value)}>
                <option value="">Unassigned</option>
                {Array.from(new Set([...routes, ...(routeName ? [routeName] : [])])).map((route) => (
                  <option key={route} value={route}>{route}</option>
                ))}
              </select>
            </label>
            <label>
              Area / Address
              <input value={area} onChange={(e) => setArea(e.target.value)} maxLength={100} />
            </label>
            <label>
              Phone *
              <input value={phone} onChange={(e) => setPhone(e.target.value)} maxLength={100} required />
            </label>
          </div>
          {error && <p className="stock-line-error">{error}</p>}
          <div className="form-controls">
            <button type="button" className="secondary btn-compact" onClick={() => setEditing(false)}>Cancel</button>
            <button
              type="button"
              className="primary btn-compact"
              disabled={pending || !shopName.trim() || !phone.trim()}
              onClick={() => {
                setError("");
                startTransition(async () => {
                  const res = await updateCustomerAction(customer.id, {
                    customerCode: customerCode.trim(),
                    routeName: routeName.trim(),
                    shopName: shopName.trim(),
                    ownerName: ownerName.trim(),
                    area: area.trim(),
                    phone: phone.trim(),
                  });
                  if (res.error) setError(res.error);
                  else {
                    setEditing(false);
                    router.refresh();
                  }
                });
              }}
            >
              {pending ? "Saving…" : "Save changes"}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
