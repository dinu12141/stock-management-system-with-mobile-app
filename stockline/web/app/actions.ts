"use server";

import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { revalidatePath } from "next/cache";
import { apiRequest, ApiError, requireAdminSession, sessionCookie, type Session } from "./api-client";

type ActionState = { error: string };
type OfficerInvitation = {
  officer: { id: string; username: string; displayName: string; route: string; stockLocation: string };
  token: string;
};

function errorState(error: unknown): ActionState {
  return { error: error instanceof ApiError ? error.message : "Something went wrong. Try again." };
}

export async function signIn(_previous: ActionState, form: FormData): Promise<ActionState> {
  let session: Session;
  try {
    session = await apiRequest<Session>("auth/sign-in", {
      method: "POST",
      body: { username: form.get("username"), password: form.get("password") },
    });
    if (session.account.role !== "admin") {
      await apiRequest("auth/sign-out", { method: "POST", token: session.token });
      return { error: "This sign-in is for administrators. Use Field Sales for officer accounts." };
    }
  } catch (error) {
    return errorState(error);
  }

  const cookieStore = await cookies();
  cookieStore.set(sessionCookie, session.token, {
    httpOnly: true,
    sameSite: "lax",
    secure: process.env.STOCKLINE_SECURE_COOKIES !== "false" && process.env.NODE_ENV === "production",
    expires: new Date(session.expiresAt),
    path: "/",
  });
  redirect("/overview");
}

export async function signOut() {
  const cookieStore = await cookies();
  const token = cookieStore.get(sessionCookie)?.value;
  if (token) {
    try {
      await apiRequest("auth/sign-out", { method: "POST", token });
    } catch (error) {
      if (!(error instanceof ApiError) || error.status !== 401) throw error;
    }
  }
  cookieStore.delete(sessionCookie);
  redirect("/");
}

export async function createOfficer(
  _previous: ActionState & { invitation?: OfficerInvitation },
  form: FormData,
): Promise<ActionState & { invitation?: OfficerInvitation }> {
  const { token } = await requireAdminSession();
  try {
    const invitation = await apiRequest<OfficerInvitation>("officers/invitations", {
      method: "POST",
      token,
      body: {
        displayName: form.get("displayName"),
        username: form.get("username"),
        workEmail: form.get("workEmail"),
        routeId: form.get("routeId"),
        ...(form.get("stockLocationId") ? { stockLocationId: form.get("stockLocationId") } : {}),
      },
    });
    return { error: "", invitation };
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) redirect("/");
    return errorState(error);
  }
}

export async function completeOfficerSetup(form: FormData): Promise<ActionState & { done?: boolean }> {
  if (form.get("password") !== form.get("confirmation")) return { error: "The passwords do not match." };
  try {
    await apiRequest("auth/officer-setup", {
      method: "POST",
      body: { token: form.get("token"), password: form.get("password") },
    });
    return { error: "", done: true };
  } catch (error) {
    return errorState(error);
  }
}

export async function postStock(_previous: ActionState, form: FormData): Promise<ActionState> {
  const { token } = await requireAdminSession();
  const kind = form.get("kind");
  try {
    const skus = form.getAll("sku");
    const quantities = form.getAll("quantity");
    const units = form.getAll("unit");
    await apiRequest("stock/postings", {
      method: "POST",
      token,
      body: {
        id: form.get("id"),
        kind,
        destination: form.get("destination"),
        note: form.get("note"),
        lines: skus.map((sku, index) => ({ sku, quantity: Number(quantities[index]), unit: units[index] })),
      },
    });
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) redirect("/");
    return errorState(error);
  }
  redirect(kind === "transfer" ? "/transfers" : "/catalog?posted=1");
}

export async function applyCatalogImport(_previous: ActionState, form: FormData): Promise<ActionState> {
  const { token } = await requireAdminSession();
  const id = form.get("id");
  if (typeof id !== "string" || !/^[\da-f-]{36}$/i.test(id)) return { error: "Validate a file before importing." };
  let imported: number;
  try {
    const result = await apiRequest<{ imported: number }>(`imports/${id}/apply`, {
      method: "POST", token, timeout: 30_000,
    });
    imported = result.imported;
  } catch (error) {
    return errorState(error);
  }
  redirect(`/catalog?imported=${imported}`);
}

function enteredCents(value: FormDataEntryValue | null) {
  if (typeof value !== "string" || !/^\d{1,12}(\.\d{1,2})?$/.test(value.trim())) return null;
  const [whole, fractional = ""] = value.trim().split(".");
  return Number(whole) * 100 + Number(fractional.padEnd(2, "0"));
}

export async function setProductPrice(_previous: ActionState, form: FormData): Promise<ActionState & { saved?: boolean }> {
  const { token } = await requireAdminSession();
  const sku = form.get("sku");
  const priceCents = enteredCents(form.get("price"));
  if (typeof sku !== "string" || !priceCents) return { error: "Enter a positive LKR price." };
  try {
    await apiRequest(`products/${encodeURIComponent(sku)}/price`, { method: "POST", token, body: { priceCents } });
    revalidatePath("/catalog");
    return { error: "", saved: true };
  } catch (error) {
    return errorState(error);
  }
}

export async function postInvoiceAdjustment(
  _previous: ActionState, form: FormData,
): Promise<ActionState> {
  const { token } = await requireAdminSession();
  const invoice = form.get("invoice");
  const kind = form.get("kind");
  if (typeof invoice !== "string" || !/^[a-f0-9-]{36}$/i.test(invoice) ||
    (kind !== "collections" && kind !== "returns")) return { error: "Choose the original invoice." };
  const quantities = form.getAll("quantity");
  const conditions = form.getAll("condition");
  const collectedDate = form.get("collectedDate");
  const todayColombo = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Colombo", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date());
  const collectedAt = typeof collectedDate === "string" && /^\d{4}-\d{2}-\d{2}$/.test(collectedDate)
    ? (collectedDate === todayColombo ? new Date().toISOString() : `${collectedDate}T12:00:00+05:30`)
    : new Date().toISOString();
  const body = kind === "collections"
    ? { id: form.get("id"), amountCents: enteredCents(form.get("amount")), method: form.get("method"), collectedAt }
    : { id: form.get("id"), note: form.get("note"), lines: form.getAll("sku").map((sku, index) =>
        ({ sku, quantity: Number(quantities[index]), condition: conditions[index] })).filter((line) => line.quantity !== 0) };
  try {
    await apiRequest(`sales/${invoice}/${kind}`, { method: "POST", token, body });
  } catch (error) {
    return errorState(error);
  }
  redirect(`/sales?invoice=${invoice}&posted=${kind}`);
}

export async function assignCreditRecovery(_previous: ActionState, form: FormData): Promise<ActionState> {
  const { token } = await requireAdminSession();
  const invoice = form.get("invoice");
  const officerId = form.get("officerId");
  if (typeof invoice !== "string" || !/^[a-f0-9-]{36}$/i.test(invoice) || typeof officerId !== "string" || !/^[a-f0-9-]{36}$/i.test(officerId)) {
    return { error: "Select a sales officer for credit recovery." };
  }
  try {
    await apiRequest(`sales/${invoice}/assign-recovery`, { method: "POST", token, body: { officerId } });
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) redirect("/");
    return errorState(error);
  }
  redirect(`/sales?invoice=${invoice}&posted=recovery`);
}

export async function createRouteAction(name: string): Promise<{ error: string; route?: { id: string; name: string } }> {
  const { token } = await requireAdminSession();
  try {
    const route = await apiRequest<{ id: string; name: string }>("officers/routes", {
      method: "POST",
      token,
      body: { name },
    });
    revalidatePath("/officers");
    revalidatePath("/officers/new");
    return { error: "", route };
  } catch (error) {
    return errorState(error);
  }
}

export async function deleteRouteAction(routeId: string): Promise<{ error: string }> {
  const { token } = await requireAdminSession();
  try {
    await apiRequest(`officers/routes/${encodeURIComponent(routeId)}`, { method: "DELETE", token });
    revalidatePath("/officers");
    revalidatePath("/officers/new");
    return { error: "" };
  } catch (error) {
    return errorState(error);
  }
}

export async function updateOfficerRouteAction(officerId: string, routeId: string): Promise<{ error: string }> {
  const { token } = await requireAdminSession();
  try {
    await apiRequest(`officers/${encodeURIComponent(officerId)}/route`, {
      method: "PATCH",
      token,
      body: { routeId },
    });
    revalidatePath("/officers");
    return { error: "" };
  } catch (error) {
    return errorState(error);
  }
}

export async function deleteOfficerAction(officerId: string): Promise<{ error: string }> {
  const { token } = await requireAdminSession();
  try {
    await apiRequest(`officers/${encodeURIComponent(officerId)}`, { method: "DELETE", token });
    revalidatePath("/officers");
    revalidatePath("/transfers");
    return { error: "" };
  } catch (error) {
    return errorState(error);
  }
}

export async function createUnitAction(name: string): Promise<{ error: string; unit?: { id: string; name: string } }> {
  const { token } = await requireAdminSession();
  try {
    const unit = await apiRequest<{ id: string; name: string }>("stock/units", {
      method: "POST",
      token,
      body: { name },
    });
    revalidatePath("/catalog");
    revalidatePath("/catalog/stock/add");
    return { error: "", unit };
  } catch (error) {
    return errorState(error);
  }
}

export async function createCategoryAction(name: string): Promise<{ error: string; category?: { id: string; name: string } }> {
  const { token } = await requireAdminSession();
  try {
    const category = await apiRequest<{ id: string; name: string }>("stock/categories", {
      method: "POST",
      token,
      body: { name },
    });
    revalidatePath("/catalog");
    revalidatePath("/catalog/stock/add");
    return { error: "", category };
  } catch (error) {
    return errorState(error);
  }
}

export async function deleteUnitAction(unitId: string): Promise<{ error: string }> {
  const { token } = await requireAdminSession();
  try {
    await apiRequest(`stock/units/${encodeURIComponent(unitId)}`, { method: "DELETE", token });
    revalidatePath("/catalog");
    revalidatePath("/catalog/stock/add");
    return { error: "" };
  } catch (error) {
    return errorState(error);
  }
}

export async function createProductAction(input: {
  sku: string;
  name: string;
  category: string;
  unitName: string;
  packSize: number;
  price: string;
  available?: number;
}): Promise<{ error: string; product?: { sku: string; name: string; packSize: number; unitName: string; available: number; priceCents: number | null; category: string | null } }> {
  const { token } = await requireAdminSession();
  const priceTrimmed = input.price.trim();
  const priceCents = priceTrimmed ? enteredCents(priceTrimmed) : null;
  if (priceTrimmed && !priceCents) return { error: "Enter a positive LKR selling price." };
  try {
    const product = await apiRequest<{ sku: string; name: string; packSize: number; unitName: string; available: number; priceCents: number | null; category: string | null }>("stock/products", {
      method: "POST",
      token,
      body: {
        sku: input.sku,
        name: input.name,
        category: input.category,
        unitName: input.unitName,
        packSize: input.packSize,
        priceCents,
        available: input.available ?? 0,
      },
    });
    revalidatePath("/catalog");
    revalidatePath("/catalog/stock/add");
    revalidatePath("/transfers");
    return { error: "", product };
  } catch (error) {
    return errorState(error);
  }
}

export async function updateProductAction(
  sku: string,
  input: {
    name: string;
    category: string;
    unitName: string;
    packSize: number;
    available: number;
    price: string;
  },
): Promise<{ error: string }> {
  const { token } = await requireAdminSession();
  const priceTrimmed = input.price.trim();
  const priceCents = priceTrimmed ? enteredCents(priceTrimmed) : null;
  if (priceTrimmed && !priceCents) return { error: "Enter a positive LKR selling price." };
  try {
    await apiRequest(`stock/products/${encodeURIComponent(sku)}`, {
      method: "PATCH",
      token,
      body: {
        name: input.name,
        category: input.category,
        unitName: input.unitName,
        packSize: input.packSize,
        available: input.available,
        priceCents,
      },
    });
    revalidatePath("/catalog");
    revalidatePath("/catalog/stock/add");
    revalidatePath("/transfers");
    return { error: "" };
  } catch (error) {
    return errorState(error);
  }
}

export async function deleteProductAction(sku: string): Promise<{ error: string }> {
  const { token } = await requireAdminSession();
  try {
    await apiRequest(`stock/products/${encodeURIComponent(sku)}`, { method: "DELETE", token });
    revalidatePath("/catalog");
    revalidatePath("/catalog/stock/add");
    revalidatePath("/transfers");
    return { error: "" };
  } catch (error) {
    return errorState(error);
  }
}

export async function updateCompanySettingsAction(input: {
  companyName: string;
  address: string;
  phone: string;
}): Promise<{ error: string }> {
  const { token } = await requireAdminSession();
  try {
    await apiRequest("settings/company", {
      method: "PATCH",
      token,
      body: input,
    });
    revalidatePath("/sales");
    revalidatePath("/settings");
    return { error: "" };
  } catch (error) {
    return errorState(error);
  }
}

export async function updateCustomerAction(
  customerId: string,
  input: {
    customerCode: string;
    routeName: string;
    shopName: string;
    ownerName: string;
    area: string;
    phone: string;
  },
): Promise<{ error: string }> {
  const { token } = await requireAdminSession();
  try {
    await apiRequest(`customers/${encodeURIComponent(customerId)}`, {
      method: "PATCH",
      token,
      body: input,
    });
    revalidatePath("/customers");
    revalidatePath("/sales");
    return { error: "" };
  } catch (error) {
    return errorState(error);
  }
}

export async function deleteCustomerAction(customerId: string): Promise<{ error: string }> {
  const { token } = await requireAdminSession();
  try {
    await apiRequest(`customers/${encodeURIComponent(customerId)}`, {
      method: "DELETE",
      token,
    });
    revalidatePath("/customers");
    revalidatePath("/sales");
    return { error: "" };
  } catch (error) {
    return errorState(error);
  }
}
