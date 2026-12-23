"use client";

import { useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState, type SubmitEvent } from "react";
import { fetchGoogleEnabled, linkGoogle, login, type AuthError } from "../../auth";

const ERROR_MESSAGES: Record<AuthError, string> = {
  invalid_credentials: "E-mail ou senha incorretos.",
  too_many_attempts: "Muitas tentativas. Aguarde alguns minutos e tente de novo.",
  no_pending_link: "A confirmação expirou. Entre com o Google de novo.",
  google_conflict: "Esta conta já está vinculada a outra conta do Google.",
  unavailable: "Não foi possível entrar agora. Tente de novo.",
};

/** Erros que o callback do Google devolve em /login?error=... */
const GOOGLE_ERROR_MESSAGES: Record<string, string> = {
  google: "O login com Google falhou. Tente de novo.",
  google_email_unverified: "O Google não confirmou o e-mail desta conta.",
  google_conflict: ERROR_MESSAGES.google_conflict,
};

export function LoginForm() {
  const router = useRouter();
  const params = useSearchParams();
  const linking = params.get("link") === "google";
  const [googleEnabled, setGoogleEnabled] = useState(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | undefined>(
    GOOGLE_ERROR_MESSAGES[params.get("error") ?? ""],
  );

  useEffect(() => {
    const controller = new AbortController();
    fetchGoogleEnabled(controller.signal).then(setGoogleEnabled, () => {});
    return () => controller.abort();
  }, []);

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    const password = String(form.get("password"));
    setPending(true);
    setError(undefined);
    const result = linking
      ? await linkGoogle(password)
      : await login(String(form.get("email")), password);
    if (result.kind === "ok") {
      // O Next mantém esta tela montada (oculta) depois da navegação: sem limpar, ela
      // voltaria após o logout com a senha preenchida e o botão desabilitado.
      formElement.reset();
      setPending(false);
      router.replace("/");
      return;
    }
    setError(ERROR_MESSAGES[result.error]);
    setPending(false);
  }

  return (
    <>
      {linking && (
        <p>
          Já existe uma conta com o e-mail da sua conta do Google. Digite a senha dela para
          vincular as duas.
        </p>
      )}
      {/* method="post": se o JavaScript ainda não carregou, a senha não vai parar na URL. */}
      <form className="login-form" method="post" onSubmit={handleSubmit}>
        {!linking && (
          <label>
            E-mail
            <input name="email" type="email" autoComplete="username" maxLength={254} required />
          </label>
        )}
        <label>
          Senha
          <input
            name="password"
            type="password"
            autoComplete="current-password"
            maxLength={1024}
            required
          />
        </label>
        {error && (
          <p role="alert" className="form-error">
            {error}
          </p>
        )}
        <button type="submit" className="button" disabled={pending}>
          {pending ? "Entrando…" : linking ? "Vincular e entrar" : "Entrar"}
        </button>
      </form>
      {googleEnabled && !linking && (
        <p>
          <a className="button" href="/api/oauth2/authorization/google">
            Entrar com Google
          </a>
        </p>
      )}
    </>
  );
}
