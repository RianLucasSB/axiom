"use client";

import { useContext, useState } from "react";
import { AddItemForm, KIND_LABELS, type AddTarget } from "./add-item-form";
import styles from "./add-item.module.css";
import { RefreshTreeContext } from "./refresh-tree";

/** `stale`: o item foi criado, mas a árvore na tela ainda não o tem. */
type State = "initial" | "open" | "closed" | "stale";

/** Ação "Adicionar" de um nível da árvore: um botão que abre o formulário no lugar dele. */
export function AddItem(target: AddTarget) {
  const refreshTree = useContext(RefreshTreeContext);
  const [state, setState] = useState<State>("initial");
  const [refreshing, setRefreshing] = useState(false);
  const label = KIND_LABELS[target.kind];

  async function refresh() {
    setRefreshing(true);
    const refreshed = await refreshTree();
    setRefreshing(false);
    setState(refreshed ? "closed" : "stale");
  }

  if (state === "open") {
    return <AddItemForm target={target} onCreated={refresh} onCancel={() => setState("closed")} />;
  }
  if (state === "stale") {
    return (
      <div className={styles.stale}>
        <p role="alert" className="form-error">
          O item foi criado, mas não foi possível atualizar a árvore.
        </p>
        <button type="button" className="button" disabled={refreshing} onClick={refresh}>
          Atualizar árvore
        </button>
      </div>
    );
  }
  return (
    <button
      type="button"
      className={styles.add}
      aria-label={`Adicionar ${label} em ${target.parentTitle}`}
      // Ao fechar o formulário, o foco volta para o botão que o abriu.
      autoFocus={state === "closed"}
      onClick={() => setState("open")}
    >
      + Adicionar {label}
    </button>
  );
}
