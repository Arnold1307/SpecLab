const DAY_MS = 24 * 60 * 60 * 1000;

export interface TimelineRange {
  start: number;
  end: number;
}

function toMs(iso: string): number {
  // Datums-Strings ohne Uhrzeit als UTC lesen, damit die Lage nicht von der Zeitzone abhängt.
  return Date.parse(`${iso.slice(0, 10)}T00:00:00Z`);
}

/**
 * Zeitachse, die heute, alle Zieltermine und alle Zyklus-Zeiträume umfasst, mit einem Rand von zwei Wochen.
 * Ohne Daten bleibt sie um heute herum (drei Monate).
 */
export function timelineRange(dates: string[], today: Date): TimelineRange {
  const todayMs = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate());
  const values = dates.map(toMs).filter((v) => !Number.isNaN(v));
  const min = Math.min(todayMs, ...values);
  const max = Math.max(todayMs + 90 * DAY_MS, ...values);
  return { start: min - 14 * DAY_MS, end: max + 14 * DAY_MS };
}

/** Relative Lage eines Datums auf der Achse in Prozent (0 bis 100), auf den Rand begrenzt. */
export function positionPercent(iso: string, range: TimelineRange): number {
  const ms = toMs(iso);
  const share = ((ms - range.start) / (range.end - range.start)) * 100;
  return Math.min(100, Math.max(0, share));
}

export function todayPercent(today: Date, range: TimelineRange): number {
  return positionPercent(
    new Date(Date.UTC(today.getFullYear(), today.getMonth(), today.getDate())).toISOString().slice(0, 10),
    range,
  );
}

/** Ein Meilenstein gilt als überfällig, wenn der Termin vorbei ist und er nicht vollständig erledigt ist. */
export function isOverdue(targetIso: string, percent: number, today: Date): boolean {
  const todayIso = new Date(Date.UTC(today.getFullYear(), today.getMonth(), today.getDate())).toISOString().slice(0, 10);
  return percent < 100 && targetIso.slice(0, 10) < todayIso;
}
