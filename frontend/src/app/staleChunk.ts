// Ein offener Tab kennt nach einem neuen Deployment nur noch alte Chunk-Namen; Neuladen hilft.
const STALE_CHUNK = /Failed to fetch dynamically imported module|error loading dynamically imported module|Importing a module script failed/i;
export const RELOAD_KEY = 'speclab-stale-chunk-reload';
export const RELOAD_WINDOW_MS = 30_000;

export function isStaleChunkError(error: unknown): boolean {
  return error instanceof Error && STALE_CHUNK.test(error.message);
}
