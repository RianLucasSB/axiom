import type { ReactNode } from "react";

/** Páginas que não exigem sessão. */
export default function PublicLayout({ children }: { children: ReactNode }) {
  return (
    <>
      <header className="app-header">Axiom</header>
      <main className="app-main">{children}</main>
    </>
  );
}
