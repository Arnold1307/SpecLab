import { describe, expect, it } from 'vitest';

// Guard for project switching: a query whose request depends on the active project must carry the
// project in its key, otherwise React Query keeps serving the previous project's data under the same key.
const sources = import.meta.glob('/src/**/*.{ts,tsx}', { query: '?raw', import: 'default', eager: true }) as Record<string, string>;

const QUERY_CALL = /useQuery\(\{([\s\S]*?)\}\)/g;
const PROJECT_DEPENDENT = /projectId|activeProject|project\?\.id/;

describe('project-scoped queries', () => {
  it('include the project in the key whenever the request depends on the project', () => {
    const offenders: string[] = [];
    for (const [path, source] of Object.entries(sources)) {
      if (/\.test\.tsx?$/.test(path)) continue;
      for (const match of source.matchAll(QUERY_CALL)) {
        const body = match[1];
        const key = body.match(/queryKey:\s*(\[[^\]]*\])/)?.[1] ?? '';
        if (PROJECT_DEPENDENT.test(body) && !key.includes('project')) offenders.push(path);
      }
    }
    expect(offenders).toEqual([]);
  });
});
