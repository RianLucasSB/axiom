import type { Metadata } from "next";
import { Suspense } from "react";
import { LoginForm } from "./login-form";

export const metadata: Metadata = { title: "Entrar — Axiom" };

export default function LoginPage() {
  return (
    <>
      <h1>Entrar</h1>
      <Suspense fallback={<p>Carregando…</p>}>
        <LoginForm />
      </Suspense>
    </>
  );
}
