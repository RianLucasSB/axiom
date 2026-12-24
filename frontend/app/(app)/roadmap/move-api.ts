import { send } from "../../api";

export type MovableKind = "module" | "topic";
export type Direction = "UP" | "DOWN";
export type MoveError = "unauthenticated" | "not_found" | "unavailable";

const PATHS: Record<MovableKind, string> = { module: "/api/modules", topic: "/api/topics" };

/** O último pedido feito, para que cliques rápidos cheguem ao servidor na ordem em que foram dados. */
let last: Promise<unknown> = Promise.resolve();

/** Troca o item de lugar com o vizinho, dentro do mesmo pai; null quando deu certo. */
export function moveItem(
  kind: MovableKind,
  slug: string,
  direction: Direction,
): Promise<MoveError | null> {
  const result = last.then(() => requestMove(kind, slug, direction));
  last = result;
  return result;
}

async function requestMove(
  kind: MovableKind,
  slug: string,
  direction: Direction,
): Promise<MoveError | null> {
  try {
    const response = await send("POST", `${PATHS[kind]}/${slug}/move`, { direction });
    if (response.ok) return null;
    if (response.status === 401) return "unauthenticated";
    return response.status === 404 ? "not_found" : "unavailable";
  } catch {
    return "unavailable";
  }
}
