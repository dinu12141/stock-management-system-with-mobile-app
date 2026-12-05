import type { ReactNode } from "react";
import { WorkspaceLayout } from "../workspace-layout";

export default function OfficersLayout({ children }: { children: ReactNode }) {
  return <WorkspaceLayout current="officers">{children}</WorkspaceLayout>;
}
