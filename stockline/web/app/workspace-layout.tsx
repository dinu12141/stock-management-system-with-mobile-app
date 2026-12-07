import Link from "next/link";
import type { ReactNode } from "react";
import { signOut } from "./actions";
import { requireAdminSession } from "./api-client";
import { Brand } from "./brand";
import { SidebarNav } from "./sidebar-nav";

const navigation = [
  { label: "Overview", icon: "▦", href: "/overview", section: "overview" },
  { label: "Catalog & stock", icon: "◇", href: "/catalog", section: "catalog" },
  { label: "Stock transfers", icon: "⇄", href: "/transfers", section: "transfers" },
  { label: "Sales & collections", icon: "▤", href: "/sales", section: "sales" },
  { label: "Customers", icon: "♙", href: "/customers", section: "customers" },
  { label: "Sales officers", icon: "♧", href: "/officers", section: "officers" },
  { label: "Returns", icon: "↶", href: "/returns", section: "returns" },
  { label: "Reports", icon: "▥", href: "/reports", section: "reports" },
  { label: "Invoice settings", icon: "⚙", href: "/settings", section: "settings" },
];

export async function WorkspaceLayout({ children, current }: { children: ReactNode; current: "overview" | "officers" | "transfers" | "catalog" | "customers" | "sales" | "returns" | "reports" | "settings" }) {
  const { account } = await requireAdminSession();
  const initials = account.displayName.split(/\s+/).slice(0, 2).map((word) => word[0]).join("").toUpperCase();
  return (
    <div className="workspace">
      <aside className="sidebar">
        <Link href="/overview" className="brand-link"><Brand /></Link>
        <SidebarNav items={navigation} current={current} />
        <div className="sidebar-account">
          <span className="sidebar-avatar" aria-hidden="true">{initials}</span>
          <span>{account.displayName}<small>Inventory admin</small></span>
          <form action={signOut}><button type="submit" aria-label="Sign out">⇥</button></form>
        </div>
      </aside>
      <div className="workspace-content">
        <header className="topbar"><span>Distribution workspace</span><span>Sri Lanka / LKR</span></header>
        <main className="content">{children}</main>
      </div>
    </div>
  );
}
