import Link from "next/link";
import type { ReactNode } from "react";
import { signOut } from "../actions";
import { requireAdminSession } from "../api-client";
import { Brand } from "../brand";

export default async function OfficersLayout({ children }: { children: ReactNode }) {
  const { account } = await requireAdminSession();
  return (
    <div className="workspace">
      <aside className="sidebar">
        <Link href="/officers" className="brand-link"><Brand /></Link>
        <nav aria-label="Admin workspace">
          <Link href="/officers" aria-current="page">Sales officers</Link>
        </nav>
        <div className="sidebar-account">
          <span>{account.displayName}</span>
          <form action={signOut}><button type="submit">Sign out</button></form>
        </div>
      </aside>
      <div className="workspace-content">
        <header className="topbar">Distribution workspace</header>
        <main className="content">{children}</main>
      </div>
    </div>
  );
}
