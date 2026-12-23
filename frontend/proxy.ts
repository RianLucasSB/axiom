import { NextResponse, type NextRequest } from "next/server";

/**
 * Checagem otimista: sem o cookie de sessão do backend, vai direto para o
 * login. Um cookie vencido passa por aqui e é barrado pelo AppShell, que
 * consulta /api/me. Quem protege os dados é o backend.
 */
export function proxy(request: NextRequest) {
  if (request.cookies.has("AXIOM_SESSION")) return NextResponse.next();
  return NextResponse.redirect(new URL("/login", request.url));
}

export const config = {
  // Toda rota exige sessão, exceto API, arquivos estáticos e as páginas de app/(public).
  matcher: "/((?!api/|_next/|login$|demo/|.*\\.).*)",
};
