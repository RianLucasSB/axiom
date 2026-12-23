/** Requisição que muda estado na API. Leituras usam `fetch` direto. */
export async function send(
  method: "POST" | "PUT" | "DELETE",
  path: string,
  body?: object,
): Promise<Response> {
  // O backend exige o cookie XSRF-TOKEN repetido em um header (proteção CSRF).
  // Qualquer GET na API devolve esse cookie.
  if (!csrfToken()) await fetch("/api/auth/methods", { cache: "no-store" });
  return fetch(path, {
    method,
    headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": csrfToken() },
    body: body && JSON.stringify(body),
  });
}

function csrfToken(): string {
  return document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1] ?? "";
}
