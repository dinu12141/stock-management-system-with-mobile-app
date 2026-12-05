import { ApiError, apiRequest, getAdminSession } from "../../../api-client";

export async function POST(request: Request) {
  const admin = await getAdminSession();
  if (!admin) return Response.json({ message: "Sign in again to continue." }, { status: 401 });
  if (Number(request.headers.get("content-length")) > 5 * 1024 * 1024 + 4096) {
    return Response.json({ message: "Use a file no larger than 5 MB." }, { status: 413 });
  }
  const form = await request.formData().catch(() => null);
  const file = form?.get("file");
  if (!(file instanceof File) || file.size > 5 * 1024 * 1024) {
    return Response.json({ message: "Choose a CSV or XLSX file no larger than 5 MB." }, { status: 400 });
  }
  const body = new FormData();
  body.set("file", file);
  try {
    const preview = await apiRequest("imports/preview", { method: "POST", body, token: admin.token, timeout: 30_000 });
    return Response.json(preview, { headers: { "Cache-Control": "no-store" } });
  } catch (error) {
    if (error instanceof ApiError) return Response.json({ message: error.message }, { status: error.status });
    throw error;
  }
}
