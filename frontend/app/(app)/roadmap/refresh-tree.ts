import { createContext } from "react";

/**
 * Busca a árvore de novo depois de uma mudança no currículo, sem desmontá-la: os nós abertos
 * continuam abertos. Devolve false se não foi possível; a árvore anterior continua na tela.
 */
export const RefreshTreeContext = createContext<() => Promise<boolean>>(async () => false);
