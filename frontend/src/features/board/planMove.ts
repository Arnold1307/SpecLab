import type { Stage } from '@/api/types';

const STAGE_ORDER: Record<Stage, number> = {
  DRAFT: 0,
  APPROVAL: 1,
  APPROVED: 2,
  IMPLEMENTATION: 3,
  DEV_TEST: 4,
  IN_DEMO: 5,
  DEMO_DONE: 6,
  STAGING: 7,
  IN_ACCEPTANCE: 8,
  ACCEPTED: 9,
  PRODUCTION: 10,
  RELEASED: 11,
  ARCHIVED: 12,
};

export function planMove(from: Stage, to: Stage): 'none' | 'forward' | 'backward' {
  const d = STAGE_ORDER[to] - STAGE_ORDER[from];
  return d === 0 ? 'none' : d > 0 ? 'forward' : 'backward';
}
