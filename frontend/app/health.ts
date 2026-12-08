export type HealthResult =
  | { kind: "ok"; status: string }
  | { kind: "error"; message: string };

/**
 * Consulta GET /api/health (encaminhado pelo proxy do Next ao backend) e
 * normaliza qualquer falha em uma mensagem de erro legível.
 */
export async function fetchHealth(signal?: AbortSignal): Promise<HealthResult> {
  let response: Response;
  try {
    response = await fetch("/api/health", { cache: "no-store", signal });
  } catch (error) {
    if (signal?.aborted) throw error;
    return {
      kind: "error",
      message: "Não foi possível contatar o servidor do frontend.",
    };
  }

  if (!response.ok) {
    return {
      kind: "error",
      message: `Backend indisponível: /api/health respondeu HTTP ${response.status}. Verifique se o backend está rodando em http://localhost:8080.`,
    };
  }

  try {
    const body: unknown = await response.json();
    if (
      typeof body === "object" &&
      body !== null &&
      "status" in body &&
      typeof body.status === "string"
    ) {
      return { kind: "ok", status: body.status };
    }
  } catch {
    // corpo não é JSON: cai no erro abaixo
  }
  return {
    kind: "error",
    message: "Resposta inesperada de /api/health (esperado JSON com campo \"status\").",
  };
}
