import { randomUUID } from "node:crypto";
import { apiRequest, readSessionToken, requireAdminSession, type Officer } from "../api-client";
import { WorkspaceLayout } from "../workspace-layout";
import { StockPostingForm, type StockProduct } from "../stock-posting-form";

type TransferData = {
  products: StockProduct[];
  officerStocks?: Record<string, StockProduct[]>;
  latest: { id: string; officer: string; location: string | null; kind?: string; quantity: number; postedAt: string } | null;
};

export default async function TransfersPage() {
  const token = await readSessionToken();
  const [, { products, latest, officerStocks }, officers] = await Promise.all([
    requireAdminSession(),
    apiRequest<TransferData>("transfers", { token }),
    apiRequest<Officer[]>("officers", { token }),
  ]);
  const id = randomUUID();
  return (
    <WorkspaceLayout current="transfers">
      <div className="page-heading">
        <div>
          <h1>Stock transfers</h1>
          <p>Allocate warehouse stock to a sales officer or return officer stock back to Main Warehouse.</p>
        </div>
      </div>
      <StockPostingForm key={id} id={id} products={products} officerStocks={officerStocks} transfer destinations={
        officers.flatMap((officer) => officer.stockLocation && officer.status !== "disabled"
          ? [{ id: officer.id, name: officer.displayName, detail: officer.stockLocation }] : [])
      } />
      <section className="latest-transfer">
        <h2>Latest posted transfer</h2>
        {latest ? (
          <p>
            {latest.kind === "return_to_warehouse"
              ? `${latest.officer} → Main Warehouse`
              : `Main Warehouse → ${latest.location ? `${latest.location} · ` : ""}${latest.officer}`}
            {" "}· {latest.quantity} pcs ·{" "}
            {new Intl.DateTimeFormat("en-LK", {
              dateStyle: "medium", timeStyle: "short", timeZone: "Asia/Colombo",
            }).format(new Date(latest.postedAt))}
          </p>
        ) : <p>No transfers posted yet.</p>}
        {latest && <span className="status-badge">Posted</span>}
      </section>
    </WorkspaceLayout>
  );
}
