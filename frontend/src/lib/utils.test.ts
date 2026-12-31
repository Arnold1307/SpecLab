import { describe, expect, it } from 'vitest';
import { cn } from '@/lib/utils';

describe('cn', () => {
  it('lets the later Tailwind utility win over a conflicting earlier one', () => {
    expect(cn('p-2 text-sm', 'p-4')).toBe('text-sm p-4');
  });

  it('drops falsy values and keeps conditional classes', () => {
    expect(cn('font-bold', null, undefined, 'rounded')).toBe('font-bold rounded');
    const hidden = (flag: boolean) => cn('font-bold', flag && 'hidden', 'rounded');
    expect(hidden(false)).toBe('font-bold rounded');
    expect(hidden(true)).toBe('font-bold hidden rounded');
  });
});
