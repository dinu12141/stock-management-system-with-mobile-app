import Link from "next/link";
import { Brand } from "./brand";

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

export function WorkspaceContentSkeleton() {
  return (
    <div aria-busy="true" aria-label="Loading workspace section">
      <div className="nav-progress" />
      <div className="page-heading">
        <div>
          <div className="skeleton skeleton-title" />
          <div className="skeleton skeleton-subtitle" />
        </div>
        <div className="skeleton skeleton-button" />
      </div>
      <div className="officer-metrics">
        {[0, 1, 2].map((i) => (
          <section className="card skeleton-card" key={i}>
            <div className="skeleton skeleton-line-sm" />
            <div className="skeleton skeleton-value" />
            <div className="skeleton skeleton-line-md" />
          </section>
        ))}
      </div>
      <section className="card skeleton-table-card">
        <div className="skeleton skeleton-line-md" />
        {[0, 1, 2, 3, 4].map((row) => (
          <div className="skeleton skeleton-row" key={row} />
        ))}
      </section>
    </div>
  );
}

export function WorkspacePageSkeleton({ current }: { current: string }) {
  return (
    <div className="workspace">
      <aside className="sidebar">
        <Link href="/overview" className="brand-link"><Brand /></Link>
        <nav aria-label="Admin workspace">
          <p>Workspace</p>
          {navigation.map(({ label, icon, href, section }) => (
            <Link href={href} key={label} aria-current={current === section ? "page" : undefined}>
              <span aria-hidden="true">{icon}</span>
              {label}
            </Link>
          ))}
        </nav>
      </aside>
      <div className="workspace-content">
        <header className="topbar"><span>Distribution workspace</span><span>Sri Lanka / LKR</span></header>
        <main className="content">
          <WorkspaceContentSkeleton />
        </main>
      </div>
    </div>
  );
}
