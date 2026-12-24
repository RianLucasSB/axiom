"use client";

import { useContext, useState } from "react";
import { moveItem, type Direction, type MovableKind, type MoveError } from "./move-api";
import styles from "./move-buttons.module.css";
import { RefreshTreeContext } from "./refresh-tree";

const KIND_LABELS: Record<MovableKind, string> = { module: "Module", topic: "Topic" };

const ERROR_MESSAGES: Record<MoveError, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  not_found: "Este item não existe mais. Recarregue a página.",
  unavailable: "Não foi possível mover agora. Tente de novo.",
};

/** `stale`: a ordem foi gravada, mas a árvore na tela ainda não a mostra. */
type Result = "none" | "moved" | "stale" | MoveError;

type Props = {
  kind: MovableKind;
  slug: string;
  title: string;
  /** Posição entre os irmãos, a partir de 1. */
  position: number;
  /** Quantos irmãos há, contando o próprio item. */
  count: number;
};

/** Botões que sobem e descem o item dentro do mesmo pai. */
export function MoveButtons({ kind, slug, title, position, count }: Props) {
  const refreshTree = useContext(RefreshTreeContext);
  const [result, setResult] = useState<Result>("none");

  async function refresh() {
    setResult((await refreshTree()) ? "moved" : "stale");
  }

  async function move(direction: Direction) {
    const error = await moveItem(kind, slug, direction);
    if (error) setResult(error);
    else await refresh();
  }

  function button(direction: Direction, atEdge: boolean) {
    return (
      <button
        type="button"
        className={styles.button}
        aria-label={`Mover ${KIND_LABELS[kind]} ${title} para ${direction === "UP" ? "cima" : "baixo"}`}
        // Não `disabled`: ao chegar à ponta, o botão perderia o foco de quem usa o teclado.
        aria-disabled={atEdge}
        onClick={() => {
          if (!atEdge) void move(direction);
        }}
      >
        <span aria-hidden="true">{direction === "UP" ? "↑" : "↓"}</span>
      </button>
    );
  }

  return (
    <>
      <span className={styles.buttons}>
        {button("UP", position === 1)}
        {button("DOWN", position === count)}
        <span role="status" className={styles.announcement}>
          {result === "moved" && `${title}: posição ${position} de ${count}`}
        </span>
      </span>
      {result === "stale" && (
        <div className={styles.error}>
          <p role="alert" className="form-error">
            A ordem foi salva, mas não foi possível atualizar a árvore.
          </p>
          <button type="button" className="button" onClick={refresh}>
            Atualizar árvore
          </button>
        </div>
      )}
      {result !== "none" && result !== "moved" && result !== "stale" && (
        <p role="alert" className={`form-error ${styles.error}`}>
          {ERROR_MESSAGES[result]}
        </p>
      )}
    </>
  );
}
