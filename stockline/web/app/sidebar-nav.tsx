"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useState } from "react";

export type NavItem = {
  label: string;
  icon: string;
  href: string;
  section: string;
};

export function SidebarNav({ items, current }: { items: NavItem[]; current: string }) {
  const pathname = usePathname();
  const [pending, setPending] = useState<{ section: string; fromPath: string } | null>(null);

  const isNavigating = pending !== null && pending.fromPath === pathname && pending.section !== current;
  const activeSection = isNavigating ? pending.section : current;

  return (
    <>
      {isNavigating && (
        <div className="nav-progress" role="progressbar" aria-label="Loading page" />
      )}
      <nav aria-label="Admin workspace">
        <p>Workspace</p>
        {items.map(({ label, icon, href, section }) => (
          <Link
            href={href}
            key={label}
            aria-current={activeSection === section ? "page" : undefined}
            onClick={() => {
              if (section !== current) setPending({ section, fromPath: pathname });
            }}
          >
            <span aria-hidden="true">{icon}</span>
            {label}
          </Link>
        ))}
      </nav>
    </>
  );
}
