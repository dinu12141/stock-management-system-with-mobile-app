"use client";

import { useActionState } from "react";
import { setProductPrice } from "../actions";

export function ProductPriceForm({ sku, priceCents }: { sku: string; priceCents: number | null }) {
  const [state, action, pending] = useActionState(setProductPrice, { error: "" });
  return (
    <details>
      <summary>{priceCents == null ? "Set price" : `LKR ${(priceCents / 100).toFixed(2)}`}</summary>
      <form action={action} className="price-form">
        <input type="hidden" name="sku" value={sku} />
        <input aria-label={`Selling price for ${sku}`} name="price" inputMode="decimal" required defaultValue={priceCents == null ? "" : (priceCents / 100).toFixed(2)} />
        <button type="submit" className="secondary" disabled={pending}>Save</button>
        {state.error && <p role="alert">{state.error}</p>}
        {state.saved && <p className="hint" role="status">Price saved.</p>}
      </form>
    </details>
  );
}
