import { describe, expect, it } from 'vitest';
import { cycleApi } from './cycleApi';

describe('cycleApi', () => {
  it('bietet die Zyklus-Aktionen an', () => {
    expect(typeof cycleApi.board).toBe('function');
    expect(typeof cycleApi.assign).toBe('function');
  });
});
