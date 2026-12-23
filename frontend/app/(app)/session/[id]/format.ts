/** Ex.: 3725 → "01:02:05". */
export function formatClock(totalSeconds: number): string {
  const parts = [Math.floor(totalSeconds / 3600), Math.floor(totalSeconds / 60) % 60, totalSeconds % 60];
  return parts.map((part) => String(part).padStart(2, "0")).join(":");
}

/** Ex.: 65 → "1 h 5 min". A API arredonda para baixo: zero é uma sessão de menos de um minuto. */
export function formatMinutes(total: number): string {
  if (total === 0) return "menos de 1 min";
  const hours = Math.floor(total / 60);
  const minutes = total % 60;
  return [hours && `${hours} h`, minutes && `${minutes} min`].filter(Boolean).join(" ");
}
