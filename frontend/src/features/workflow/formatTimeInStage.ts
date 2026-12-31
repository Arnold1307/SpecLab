export function formatTimeInStage(seconds: number): string {
  if (seconds < 60) return '< 1 Min in Phase';
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return `${minutes} Min in Phase`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours} Std in Phase`;
  const days = Math.floor(hours / 24);
  return `${days} ${days === 1 ? 'Tag' : 'Tage'} in Phase`;
}

/**
 * Sekunden seit einem ISO-Zeitstempel. Ungültige oder fehlende Werte ergeben 0,
 * damit nie „NaN“ angezeigt wird.
 */
export function secondsSince(isoTimestamp: string | null | undefined, now: number = Date.now()): number {
  if (!isoTimestamp) return 0;
  const start = Date.parse(isoTimestamp);
  if (Number.isNaN(start)) return 0;
  return Math.max(0, Math.floor((now - start) / 1000));
}
