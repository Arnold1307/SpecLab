import { describe, expect, it } from 'vitest';
import { filterCards } from './filterCards';

const cards = [
  { key: 'PROJ-1', title: 'Login mit SSO', stageHint: 'Wartet auf Freigabe' },
  { key: 'PROJ-2', title: 'Export als CSV', stageHint: 'In Arbeit' },
];

describe('filterCards', () => {
  it('lässt bei leerer Suche alle Karten stehen', () => {
    expect(filterCards(cards, '   ')).toHaveLength(2);
  });
  it('findet Treffer im Titel ohne Rücksicht auf Groß- und Kleinschreibung', () => {
    expect(filterCards(cards, 'sso').map((c) => c.key)).toEqual(['PROJ-1']);
  });
  it('findet Treffer im Schlüssel und im Phasenhinweis', () => {
    expect(filterCards(cards, 'proj-2').map((c) => c.key)).toEqual(['PROJ-2']);
    expect(filterCards(cards, 'freigabe').map((c) => c.key)).toEqual(['PROJ-1']);
  });
});
