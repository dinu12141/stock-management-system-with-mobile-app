import { shiftedDay, today } from "../sales-data";

export type ReportMode = "monthly" | "daily" | "salespeople";
export type ReportParams = Record<string, string | string[] | undefined>;

function calendarDate(value: unknown): value is string {
  if (typeof value !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(value) || value.startsWith("0000")) return false;
  const parsed = new Date(value);
  return Number.isFinite(parsed.getTime()) && parsed.toISOString().slice(0, 10) === value;
}

export function reportFilters(mode: ReportMode, params: ReportParams) {
  const current = today();
  const month = typeof params.month === "string" && calendarDate(params.month + "-01") ? params.month : current.slice(0, 7);
  const start = calendarDate(params.from) ? params.from : shiftedDay(current, -6);
  const end = calendarDate(params.to) ? params.to : current;
  const validRange = start <= end && Date.parse(end) - Date.parse(start) <= 366 * 86400000;
  const from = mode === "daily" ? (validRange ? start : shiftedDay(current, -6)) : month + "-01";
  const monthEnd = new Date(Date.parse(month + "-01"));
  monthEnd.setUTCMonth(monthEnd.getUTCMonth() + 1);
  const to = mode === "daily" ? (validRange ? end : current) : shiftedDay(monthEnd.toISOString().slice(0, 10), -1);
  const route = typeof params.route === "string" ? params.route.slice(0, 100) : "";
  const q = typeof params.q === "string" ? params.q.trim().slice(0, 100) : "";
  return { month, from, to, route, q, validRange };
}
