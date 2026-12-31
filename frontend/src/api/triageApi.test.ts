import { describe, expect, it } from 'vitest';
import { triageKeys } from './triageApi';

describe('triageKeys', () => {
  it('trennt die Einträge nach Projekt', () => {
    expect(triageKeys.list('p-1')).toEqual(['triage', 'project', 'p-1']);
    expect(triageKeys.list()).toEqual(['triage', 'project', 'all']);
  });
});
