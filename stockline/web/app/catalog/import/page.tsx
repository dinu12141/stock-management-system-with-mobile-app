import Link from "next/link";
import { requireAdminSession } from "../../api-client";
import { WorkspaceLayout } from "../../workspace-layout";
import { ImportForm } from "./import-form";

export default async function CatalogImportPage() {
  await requireAdminSession();
  return (
    <WorkspaceLayout current="catalog">
      <div className="page-heading">
        <div><h1>Bulk product import</h1><p>Validate a CSV or Excel file before adding products to the catalog.</p></div>
        <Link className="button secondary" href="/catalog">← Back to catalog</Link>
      </div>
      <ImportForm />
    </WorkspaceLayout>
  );
}
