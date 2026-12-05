import { apiRequest, getAdminSession } from "../../api-client";
import { csvResponse, invoiceNumber, type Invoice } from "../../sales-data";

export async function GET(request: Request) {
  const session = await getAdminSession();
  if (!session) return new Response("Sign in required.", { status: 401 });
  const params = new URL(request.url).searchParams;
  const filters = new URLSearchParams();
  for (const name of ["q", "day", "officer", "method", "area"]) {
    filters.set(name, (params.get(name) ?? "").slice(0, 100));
  }
  const rows: (string | number)[][] = [["Invoice", "Shop", "Area", "Salesperson", "Payment type", "Total LKR", "Received LKR", "Outstanding LKR"]];
  for (let page = 1; page <= 10000; page++) {
    filters.set("page", String(page));
    const result = await apiRequest<{ invoices: Invoice[]; total: number }>(`sales?${filters}`, { token: session.token });
    rows.push(...result.invoices.map(invoice => [invoiceNumber(invoice), invoice.shop, invoice.area,
      invoice.salesperson, invoice.method, Number(invoice.total) / 100, Number(invoice.received) / 100, Number(invoice.outstanding) / 100]));
    if (page * 25 >= result.total) break;
  }
  return csvResponse(rows, "stockline-sales.csv");
}
