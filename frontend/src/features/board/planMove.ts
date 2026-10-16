import type { Stage } from '@/api/types';

const ORDER: Stage[] = ['DRAFT', 'APPROVAL', 'IMPLEMENTATION', 'DEV_TEST', 'STAGING', 'PRODUCTION'];

export function planMove(from: Stage, to: Stage): 'none' | 'forward' | 'backward' {
  const d = ORDER.indexOf(to) - ORDER.indexOf(from);
  return d === 0 ? 'none' : d > 0 ? 'forward' : 'backward';
}
