import { describe, expect, it } from 'vitest';
import { filterCards, sortCards } from './filterCards';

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

describe('sortCards', () => {
  const sorted = [
    { key: 'PROJ-10', title: 'Zebra' },
    { key: 'PROJ-2', title: 'Anker' },
  ];
  it('sortiert nach Schlüssel numerisch', () => {
    expect(sortCards(sorted, 'schluessel').map((c) => c.key)).toEqual(['PROJ-2', 'PROJ-10']);
  });
  it('sortiert nach Titel und verändert das Original nicht', () => {
    expect(sortCards(sorted, 'titel').map((c) => c.title)).toEqual(['Anker', 'Zebra']);
    expect(sorted[0].key).toBe('PROJ-10');
  });
});
