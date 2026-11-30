"use server";

import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { apiRequest, ApiError, requireAdminSession, sessionCookie, type Session } from "./api-client";

type ActionState = { error: string };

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
  redirect("/officers");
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

export async function createOfficer(_previous: ActionState, form: FormData): Promise<ActionState> {
  const { token } = await requireAdminSession();
  try {
    await apiRequest("officers", {
      method: "POST",
      token,
      body: {
        displayName: form.get("displayName"),
        username: form.get("username"),
        password: form.get("password"),
      },
    });
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) redirect("/");
    return errorState(error);
  }
  redirect("/officers?created=1");
}
