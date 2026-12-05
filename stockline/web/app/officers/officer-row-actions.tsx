"use client";

import { useState, useTransition } from "react";
import { deleteOfficerAction, updateOfficerRouteAction } from "../actions";

export function OfficerRouteEditor({
  officerId,
  currentRouteId,
  routes,
}: {
  officerId: string;
  currentRouteId: string | null | undefined;
  routes: { id: string; name: string }[];
}) {
  const [routeId, setRouteId] = useState(currentRouteId ?? "");
  const [saved, setSaved] = useState(false);
  const [error, setError] = useState("");
  const [pending, startTransition] = useTransition();

  return (
    <div className="inline-route-cell">
      <div className="inline-control-row">
        <select
          aria-label="Change officer route"
          value={routeId}
          disabled={pending}
          onChange={(e) => {
            setRouteId(e.target.value);
            setSaved(false);
            setError("");
          }}
        >
          <option value="">Unassigned</option>
          {routes.map((r) => (
            <option key={r.id} value={r.id}>{r.name}</option>
          ))}
        </select>
        {routeId && routeId !== (currentRouteId ?? "") && (
          <button
            type="button"
            className="secondary btn-compact"
            disabled={pending}
            onClick={() => {
              setError("");
              startTransition(async () => {
                const res = await updateOfficerRouteAction(officerId, routeId);
                if (res.error) setError(res.error);
                else setSaved(true);
              });
            }}
          >
            {pending ? "…" : "Save"}
          </button>
        )}
      </div>
      {saved && <span className="hint">Updated</span>}
      {error && <span className="stock-line-error">{error}</span>}
    </div>
  );
}

export function DeleteOfficerButton({ officerId, displayName }: { officerId: string; displayName: string }) {
  const [confirming, setConfirming] = useState(false);
  const [error, setError] = useState("");
  const [pending, startTransition] = useTransition();

  return (
    <div className="inline-delete-cell">
      {!confirming ? (
        <button
          type="button"
          className="secondary btn-compact danger-outline"
          disabled={pending}
          onClick={() => {
            setConfirming(true);
            setError("");
          }}
        >
          Delete
        </button>
      ) : (
        <div className="inline-control-row">
          <button
            type="button"
            className="primary btn-compact danger-fill"
            disabled={pending}
            aria-label={`Confirm delete ${displayName}`}
            onClick={() => {
              setError("");
              startTransition(async () => {
                const res = await deleteOfficerAction(officerId);
                if (res.error) {
                  setError(res.error);
                  setConfirming(false);
                }
              });
            }}
          >
            {pending ? "…" : "Confirm"}
          </button>
          <button
            type="button"
            className="secondary btn-compact"
            disabled={pending}
            onClick={() => setConfirming(false)}
          >
            Cancel
          </button>
        </div>
      )}
      {error && <span className="stock-line-error">{error}</span>}
    </div>
  );
}
