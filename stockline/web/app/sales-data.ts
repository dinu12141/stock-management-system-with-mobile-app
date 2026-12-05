export type Invoice = {
  id: string; number: string; receiptRef?: string; officerId?: string; recoveryOfficerId?: string; recoverySalesperson?: string;
  shop: string; area: string; salesperson: string; route: string;
  locationId: string; location?: string; method: "cash" | "credit"; total: string; received: string;
  downPayment: string; outstanding: string; returned: string; refunded: string; occurredAt?: string; postedAt: string;
};
export type PaymentRecord = {
  id: string; amount: string; method: string; initial: boolean; collectedBy: string; collectedAt: string; postedAt: string;
};
export type Receipt = Invoice & {
  lines: { sku: string; name: string; quantity: number; priceCents: number; returned: string }[];
  payments?: PaymentRecord[];
};
export type ReportRow = {
  day: string | null; officerId: string | null; salesperson: string | null; route: string | null;
  invoices: string; gross: string; returned: string; collected: string; cash: string; credit: string; outstanding: string;
};
export type Report = { rows: ReportRow[]; routes: string[] };

const money = new Intl.NumberFormat("en-LK", { style: "currency", currency: "LKR", minimumFractionDigits: 0, maximumFractionDigits: 2 });
export const lkr = (cents: string | number | bigint) => money.format(Number(cents) / 100);
export const net = (row: ReportRow) => BigInt(row.gross) - BigInt(row.returned);
export const invoiceNumber = (invoice: Invoice) => invoice.receiptRef || `INV-${invoice.number.padStart(5, "0")}`;
export const dateTime = new Intl.DateTimeFormat("en-GB", { dateStyle: "medium", timeStyle: "short", timeZone: "Asia/Colombo" });
export const displayDay = new Intl.DateTimeFormat("en-GB", { dateStyle: "medium", timeZone: "UTC" });
export const today = () => new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Colombo", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date());
export const shiftedDay = (day: string, offset: number) => new Date(Date.parse(day) + offset * 86400000).toISOString().slice(0, 10);

export function csvResponse(rows: (string | number)[][], filename: string) {
  const cell = (value: string | number) => {
    const text = String(value);
    const safe = typeof value === "string" && /^[\s]*[=+@-]|^[\t\r\n]/.test(text) ? "'" + text : text;
    return '"' + safe.replaceAll('"', '""') + '"';
  };
  return new Response(rows.map((row) => row.map(cell).join(",")).join("\r\n"), {
    headers: { "Content-Type": "text/csv; charset=utf-8", "Content-Disposition": `attachment; filename="${filename}"`, "Cache-Control": "no-store" },
  });
}
