import type { Task } from "./tasks-api";

/** Ex.: "1 de 3 concluídas". */
export function summary(tasks: Task[]): string {
  const done = tasks.filter(({ status }) => status === "DONE").length;
  return `${done} de ${tasks.length} ${tasks.length === 1 ? "concluída" : "concluídas"}`;
}
