import { ReportPage } from "../report-page";
import type { ReportParams } from "../report-data";

export default function Page({ searchParams }: { searchParams: Promise<ReportParams> }) {
  return <ReportPage mode="daily" searchParams={searchParams} />;
}
