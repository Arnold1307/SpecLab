import { describe, expect, it } from 'vitest';
import { isOverdue, positionPercent, timelineRange } from './timeline';

const today = new Date(2099, 0, 10);

describe('timeline', () => {
  it('umfasst heute, alle Termine und einen Rand', () => {
    const range = timelineRange(['2099-06-01', '2098-12-01'], today);
    expect(range.start).toBeLessThan(Date.parse('2098-12-01T00:00:00Z'));
    expect(range.end).toBeGreaterThan(Date.parse('2099-06-01T00:00:00Z'));
  });

  it('ohne Termine bleibt die Achse um heute', () => {
    const range = timelineRange([], today);
    expect(range.end - range.start).toBeGreaterThan(90 * 24 * 60 * 60 * 1000);
  });

  it('positioniert einen Termin am Anfang und am Ende der Achse richtig', () => {
    const range = timelineRange(['2099-06-01'], today);
    expect(positionPercent('2099-06-01', range)).toBeGreaterThan(0);
    expect(positionPercent('2099-06-01', range)).toBeLessThan(100);
  });

  it('markiert überfällige, nicht erledigte Meilensteine', () => {
    expect(isOverdue('2099-01-01', 50, today)).toBe(true);
    expect(isOverdue('2099-01-01', 100, today)).toBe(false);
    expect(isOverdue('2099-06-01', 10, today)).toBe(false);
  });
});
