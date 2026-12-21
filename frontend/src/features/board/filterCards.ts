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
