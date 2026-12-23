export type CurrentUser = {
  id: string;
  email: string;
  name: string;
  authMethods: string[];
  timezone: string;
};

export type AuthError =
  | "invalid_credentials"
  | "too_many_attempts"
  | "no_pending_link"
  | "google_conflict"
  | "unavailable";

export type AuthResult =
  | { kind: "ok"; user: CurrentUser }
  | { kind: "error"; error: AuthError };

const KNOWN_ERRORS: readonly string[] = [
  "invalid_credentials",
  "too_many_attempts",
  "no_pending_link",
  "google_conflict",
] satisfies AuthError[];

/** Usuário da sessão atual, ou null se não houver sessão. Lança em falha de rede ou do backend. */
export async function fetchCurrentUser(signal?: AbortSignal): Promise<CurrentUser | null> {
  const response = await fetch("/api/me", { cache: "no-store", signal });
  if (response.status === 401) return null;
  if (!response.ok) throw new Error(`/api/me respondeu HTTP ${response.status}`);
  return (await response.json()) as CurrentUser;
}

/** Se o backend tem as credenciais do Google configuradas. */
export async function fetchGoogleEnabled(signal?: AbortSignal): Promise<boolean> {
  const response = await fetch("/api/auth/methods", { cache: "no-store", signal });
  if (!response.ok) return false;
  const methods = (await response.json()) as { google?: boolean };
  return methods.google === true;
}

export function login(email: string, password: string): Promise<AuthResult> {
  return authenticate("/api/auth/login", { email, password });
}

/** Confirma, com a senha da conta, o vínculo iniciado por um login com Google. */
export function linkGoogle(password: string): Promise<AuthResult> {
  return authenticate("/api/auth/google/link", { password });
}

export async function logout(): Promise<void> {
  const response = await post("/api/auth/logout");
  if (!response.ok) throw new Error(`/api/auth/logout respondeu HTTP ${response.status}`);
}

async function authenticate(path: string, body: object): Promise<AuthResult> {
  try {
    const response = await post(path, body);
    const data: unknown = await response.json();
    if (response.ok) return { kind: "ok", user: data as CurrentUser };
    const code = (data as { error?: string }).error ?? "";
    if (KNOWN_ERRORS.includes(code)) return { kind: "error", error: code as AuthError };
  } catch {
    // rede fora do ar ou resposta que não é JSON: cai no erro abaixo
  }
  return { kind: "error", error: "unavailable" };
}

async function post(path: string, body?: object): Promise<Response> {
  // O backend exige o cookie XSRF-TOKEN repetido em um header (proteção CSRF).
  // Qualquer GET na API devolve esse cookie.
  if (!csrfToken()) await fetch("/api/auth/methods", { cache: "no-store" });
  return fetch(path, {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": csrfToken() },
    body: body && JSON.stringify(body),
  });
}

function csrfToken(): string {
  return document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1] ?? "";
}
