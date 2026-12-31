import { beforeEach, describe, expect, it } from 'vitest';
import { readRecentItems, rememberItem, RECENT_STORAGE_KEY } from './recentItems';

describe('recentItems', () => {
  beforeEach(() => window.localStorage.clear());

  it('legt das zuletzt geöffnete Ticket nach vorne und vermeidet Doppelte', () => {
    rememberItem({ key: 'PROJ-1', title: 'Eins' });
    rememberItem({ key: 'PROJ-2', title: 'Zwei' });
    rememberItem({ key: 'PROJ-1', title: 'Eins neu' });
    expect(readRecentItems()).toEqual([
      { key: 'PROJ-1', title: 'Eins neu' },
      { key: 'PROJ-2', title: 'Zwei' },
    ]);
  });

  it('hält höchstens fünf Einträge', () => {
    for (let i = 1; i <= 7; i++) rememberItem({ key: `PROJ-${i}`, title: `T${i}` });
    expect(readRecentItems()).toHaveLength(5);
    expect(readRecentItems()[0].key).toBe('PROJ-7');
  });

  it('ignoriert kaputte Werte im Speicher', () => {
    window.localStorage.setItem(RECENT_STORAGE_KEY, '{kaputt');
    expect(readRecentItems()).toEqual([]);
    window.localStorage.setItem(RECENT_STORAGE_KEY, JSON.stringify([{ key: 'X' }, { key: 'PROJ-3', title: 'Ok' }]));
    expect(readRecentItems()).toEqual([{ key: 'PROJ-3', title: 'Ok' }]);
  });
});
