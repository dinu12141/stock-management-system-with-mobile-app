import { randomUUID } from "node:crypto";
import Link from "next/link";
import { apiRequest, requireAdminSession } from "../../../api-client";
import { StockPostingForm, type StockDestination, type StockProduct } from "../../../stock-posting-form";
import { WorkspaceLayout } from "../../../workspace-layout";

export default async function AddStockPage() {
  const { token } = await requireAdminSession();
  const [{ products }, { locations, units, categories }] = await Promise.all([
    apiRequest<{ products: StockProduct[] }>("transfers", { token }),
    apiRequest<{ locations: StockDestination[]; units: { id: string; name: string }[]; categories: string[] }>("stock/options", { token }),
  ]);
  const id = randomUUID();
  return (
    <WorkspaceLayout current="catalog">
      <div className="page-heading">
        <div><h1>Add stock</h1><p>Post an opening balance, direct stock addition, or create new SKUs, categories and units.</p></div>
        <Link className="button secondary" href="/catalog">← Back to catalog</Link>
      </div>
      <StockPostingForm key={id} id={id} products={products} destinations={locations} units={units} categories={categories} />
    </WorkspaceLayout>
  );
}
