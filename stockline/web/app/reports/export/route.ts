import { ApiError, apiRequest, getAdminSession } from "../../api-client";
import { csvResponse, net, type Report } from "../../sales-data";

export async function GET(request: Request) {
  const session = await getAdminSession();
  if (!session) return new Response("Sign in required.", { status: 401 });
  const { searchParams } = new URL(request.url);
  const query = new URLSearchParams();
  for (const key of ["from", "to", "route"]) query.set(key, searchParams.get(key) ?? "");
  try {
    const report = await apiRequest<Report>(`reports?${query}`, { token: session.token });
    return csvResponse([["Date", "Invoices", "Gross LKR", "Returns LKR", "Net LKR", "Collected LKR"],
      ...report.rows.filter(row => row.day).map(row =>
        [row.day!, Number(row.invoices), Number(row.gross) / 100, Number(row.returned) / 100, Number(net(row)) / 100, Number(row.collected) / 100])],
    "stockline-report.csv");
  } catch (error) {
    if (error instanceof ApiError) return new Response(error.message, { status: error.status });
    throw error;
  }
}
