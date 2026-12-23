import { Suspense, type ReactNode } from "react";
import { AppShell } from "./app-shell";

/** Páginas que exigem sessão. */
export default function AuthenticatedLayout({ children }: { children: ReactNode }) {
  return (
    // O menu lê a URL, desconhecida no prerender das rotas dinâmicas.
    <Suspense>
      <AppShell>{children}</AppShell>
    </Suspense>
  );
}
