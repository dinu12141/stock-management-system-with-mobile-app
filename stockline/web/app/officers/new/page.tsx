import Link from "next/link";
import { requireAdminSession } from "../../api-client";
import { OfficerForm } from "../../forms";

export default async function NewOfficerPage() {
  await requireAdminSession();
  return (
    <>
      <div className="page-heading">
        <div>
          <h1>Create sales officer</h1>
          <p>Set up a Field Sales login.</p>
        </div>
        <Link className="button secondary" href="/officers">Back to officers</Link>
      </div>
      <div className="officer-form"><OfficerForm /></div>
    </>
  );
}
