import { describe, it, expect } from 'vitest';
import { wordDiff } from './wordDiff';

describe('wordDiff', () => {
  it('returns one same segment for identical texts', () => {
    expect(wordDiff('Nutzer meldet sich an.', 'Nutzer meldet sich an.')).toEqual([
      { kind: 'same', text: 'Nutzer meldet sich an.' },
    ]);
  });

  it('marks inserted words and keeps the unchanged ones', () => {
    expect(wordDiff('Nutzer meldet sich an.', 'Nutzer meldet sich mit SSO an.')).toEqual([
      { kind: 'same', text: 'Nutzer meldet sich ' },
      { kind: 'added', text: 'mit SSO ' },
      { kind: 'same', text: 'an.' },
    ]);
  });

  it('marks replaced words as removed followed by added', () => {
    const segments = wordDiff('Alt gilt.', 'Neu gilt.');
    expect(segments).toEqual([
      { kind: 'removed', text: 'Alt' },
      { kind: 'added', text: 'Neu' },
      { kind: 'same', text: ' gilt.' },
    ]);
  });

  it('reproduces both texts when the segments are joined', () => {
    const before = 'Der Nutzer loggt sich ein und sieht sein Dashboard.';
    const after = 'Der Nutzer meldet sich per SSO an und sieht das Dashboard.';
    const segments = wordDiff(before, after);
    const oldText = segments.filter((s) => s.kind !== 'added').map((s) => s.text).join('');
    const newText = segments.filter((s) => s.kind !== 'removed').map((s) => s.text).join('');
    expect(oldText).toBe(before);
    expect(newText).toBe(after);
  });

  it('handles an empty side', () => {
    expect(wordDiff('', 'neu')).toEqual([{ kind: 'added', text: 'neu' }]);
    expect(wordDiff('alt', '')).toEqual([{ kind: 'removed', text: 'alt' }]);
  });
});
