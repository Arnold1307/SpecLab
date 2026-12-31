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

export type MoveRule =
  | { allowed: true; direction: 'none' | 'forward' | 'backward'; needsReason: boolean }
  | { allowed: false; reason: string };

/** Projektrollen, die Karten im Board verschieben dürfen (Backend: WorkItemAccessService.MOVE_ROLES). */
export const MOVE_ROLES: readonly string[] = ['RE', 'BA', 'DEV', 'QA', 'REVIEWER', 'PROJECT_ADMIN'];

/** Darf eine Person mit diesen Projektrollen Karten verschieben? */
export function canMoveCards(roles: readonly string[] | undefined): boolean {
  return (roles ?? []).some((r) => MOVE_ROLES.includes(r));
}

/** Vor Stages ohne Umsetzung: Entwurf und Freigabe. Entspricht StageRules.isDelivery im Backend. */
const BEFORE_DELIVERY: ReadonlySet<Stage> = new Set<Stage>(['DRAFT', 'APPROVAL']);

/**
 * Spiegelt die Regeln von StageRules.checkManualMove im Backend, damit ungültige Ziele schon beim
 * Ziehen erkennbar sind. mayMove kommt aus den Projektrollen (canMoveCards). Das Backend bleibt maßgeblich.
 */
export function moveRule(from: Stage, to: Stage, mayMove: boolean): MoveRule {
  if (!mayMove) return { allowed: false, reason: 'Das Board ist für deine Rolle in diesem Projekt nur lesbar.' };
  const direction = planMove(from, to);
  if (direction === 'none') return { allowed: true, direction, needsReason: false };
  if (to === 'APPROVAL') return { allowed: false, reason: 'In die Freigabe kommt eine Karte nur über „Zur Freigabe einreichen“.' };
  if (to === 'DRAFT') return { allowed: false, reason: 'Zurück in den Entwurf geht es nur über „Änderungen anfordern“ in der Freigabe.' };
  if (BEFORE_DELIVERY.has(from)) return { allowed: false, reason: 'Erst nach Freigabe durch RE und Dev möglich.' };
  if (to === 'PRODUCTION') return { allowed: false, reason: 'Production erreicht eine Karte nur mit einem Release.' };
  if (direction === 'forward' && to === 'STAGING') {
    return { allowed: false, reason: 'Auf Dev-Staging kommt eine Karte nur über „Auf Staging deployen“.' };
  }
  return { allowed: true, direction, needsReason: direction === 'backward' };
}
