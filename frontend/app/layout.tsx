import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "Axiom",
  description: "Personal Learning System",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="pt-BR">
      <body>
        <header className="app-header">Axiom</header>
        <main className="app-main">{children}</main>
      </body>
    </html>
  );
}
