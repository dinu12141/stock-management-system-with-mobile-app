import { apiRequest, readSessionToken, requireAdminSession } from "../api-client";
import type { CompanySettings } from "../sales/invoice-view-card";
import { WorkspaceLayout } from "../workspace-layout";
import { InvoiceSettingsForm } from "./invoice-settings-form";

export default async function SettingsPage() {
  const token = await readSessionToken();
  const [, company] = await Promise.all([
    requireAdminSession(),
    apiRequest<CompanySettings>("settings/company", { token }).catch(() => ({
      companyName: "COSMO STOCK MANAGEMENT",
      address: "",
      phone: "",
    })),
  ]);

  return (
    <WorkspaceLayout current="settings">
      <div className="page-heading">
        <div>
          <h1>Invoice settings</h1>
          <p>Edit the company name, address, and phone number printed on every invoice.</p>
        </div>
      </div>
      <InvoiceSettingsForm initial={company} />
    </WorkspaceLayout>
  );
}
