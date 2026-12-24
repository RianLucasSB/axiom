import type { ContentError } from "./content-api";

// Os mesmos limites da API ("Editar o currículo" em backend/README.md).
export const MAX_OBJECTIVE = 500;
export const MAX_URL = 2000;
export const MAX_NOTES = 2000;

export const INVALID_URL =
  "Informe um endereço completo, começando com http:// ou https://, sem espaços.";

export const CONTENT_ERROR_MESSAGES: Record<ContentError, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  not_found: "Este item não existe mais. Cancele para voltar à lista.",
  invalid_request: "Algum campo é inválido. Revise os dados e tente de novo.",
  invalid_url: INVALID_URL,
  in_use: "Há outros dados que dependem deste item.",
  unavailable: "Não foi possível concluir agora. Tente de novo.",
};

/** A mensagem de erro da URL (já sem espaços nas pontas), ou undefined se ela é válida ou vazia. */
export function urlError(url: string): string | undefined {
  if (!url) return undefined;
  // `new URL` corrige em silêncio o que a API recusa: "https:site.com", espaços e barras invertidas.
  if (!/^https?:\/\/[^/?#]/i.test(url) || /[\s\\<>"]/.test(url)) return INVALID_URL;
  try {
    // Com usuário, como em https://conhecido.com@outro.com, o link leva a outro site.
    return new URL(url).username ? INVALID_URL : undefined;
  } catch {
    return INVALID_URL;
  }
}
