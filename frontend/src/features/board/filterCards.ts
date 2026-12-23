import type { CardView } from '@/api/types';

/**
 * Freitextsuche über Schlüssel, Titel und Phasenhinweis (Groß-/Kleinschreibung egal).
 * Ein leerer Suchbegriff lässt alle Karten stehen.
 */
export function filterCards<T extends Pick<CardView, 'key' | 'title' | 'stageHint'>>(cards: T[], query: string): T[] {
  const needle = query.trim().toLowerCase();
  if (!needle) return cards;
  return cards.filter((card) => `${card.key} ${card.title} ${card.stageHint ?? ''}`.toLowerCase().includes(needle));
}

export type CardSort = 'schluessel' | 'titel';

/** Sortiert eine Kopie nach Schlüssel (numerisch aufsteigend) oder Titel; das Original bleibt unverändert. */
export function sortCards<T extends Pick<CardView, 'key' | 'title'>>(cards: T[], sort: CardSort): T[] {
  const copy = [...cards];
  if (sort === 'titel') return copy.sort((a, b) => a.title.localeCompare(b.title, 'de'));
  return copy.sort((a, b) => a.key.localeCompare(b.key, 'de', { numeric: true }));
}
