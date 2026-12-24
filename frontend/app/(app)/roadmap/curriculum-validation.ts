// Os mesmos limites da API ("Editar o currículo" em backend/README.md).
export const MAX_TITLE = 200;
export const MAX_HOURS = 1000;

/** A mensagem de erro do título (já sem espaços nas pontas), ou undefined se ele é válido. */
export function titleError(title: string): string | undefined {
  return title ? undefined : "Informe um título.";
}

/** A mensagem de erro das horas, como vieram do campo, ou undefined se elas são válidas. */
export function hoursError(hours: string): string | undefined {
  const value = Number(hours);
  return Number.isInteger(value) && value >= 1 && value <= MAX_HOURS
    ? undefined
    : `Informe um número inteiro de 1 a ${MAX_HOURS}.`;
}
