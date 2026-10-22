import { describe, expect, it } from 'vitest';
import { workshopStreamUrl } from './streamUrl';

describe('workshopStreamUrl', () => {
  it('hängt den Modus „mit Doku“ als Abfrageparameter an', () => {
    expect(workshopStreamUrl('s1', 'next', true)).toBe('/api/workshops/s1/next?withDocs=true');
    expect(workshopStreamUrl('s1', 'answers', false)).toBe('/api/workshops/s1/answers?withDocs=false');
  });
});
