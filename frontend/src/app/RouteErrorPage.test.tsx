import { describe, expect, it } from 'vitest';
import { isStaleChunkError } from './staleChunk';

describe('isStaleChunkError', () => {
  it('erkennt fehlgeschlagene Chunk-Ladevorgänge nach einem Deployment', () => {
    expect(isStaleChunkError(new TypeError('Failed to fetch dynamically imported module: http://x/assets/A-1.js'))).toBe(true);
    expect(isStaleChunkError(new TypeError('error loading dynamically imported module'))).toBe(true);
  });

  it('lässt andere Fehler unberührt', () => {
    expect(isStaleChunkError(new Error('Netzwerkfehler'))).toBe(false);
    expect(isStaleChunkError('Failed to fetch dynamically imported module')).toBe(false);
  });
});
