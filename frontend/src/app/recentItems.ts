/** Zuletzt geöffnete Tickets, lokal im Browser gespeichert (kein Server-Zustand). */
export interface RecentItem {
  key: string;
  title: string;
}

export const RECENT_STORAGE_KEY = 'speclab.recentItems';
const MAX_RECENT = 5;

export function readRecentItems(): RecentItem[] {
  try {
    const raw = window.localStorage.getItem(RECENT_STORAGE_KEY);
    const parsed: unknown = raw ? JSON.parse(raw) : [];
    if (!Array.isArray(parsed)) return [];
    return parsed.filter(
      (entry): entry is RecentItem => typeof entry?.key === 'string' && typeof entry?.title === 'string',
    );
  } catch {
    // Kaputter oder gesperrter Speicher darf die Seite nicht stören.
    return [];
  }
}

/** Legt ein Ticket nach vorne in die Liste; doppelte Einträge fallen weg, die Liste ist höchstens fünf lang. */
export function rememberItem(item: RecentItem): void {
  try {
    const rest = readRecentItems().filter((entry) => entry.key !== item.key);
    window.localStorage.setItem(RECENT_STORAGE_KEY, JSON.stringify([item, ...rest].slice(0, MAX_RECENT)));
  } catch {
    // Ignorieren: der Verlauf ist nur eine Bequemlichkeit.
  }
}
