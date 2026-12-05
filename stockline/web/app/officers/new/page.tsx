import { apiRequest, requireAdminSession, type OfficerSetupOptions } from "../../api-client";
import { OfficerForm } from "../../forms";

export default async function NewOfficerPage() {
  const { token, account } = await requireAdminSession();
  const options = await apiRequest<OfficerSetupOptions>("officers/setup-options", { token });
  return <OfficerForm options={options} admin={account.displayName} />;
}
