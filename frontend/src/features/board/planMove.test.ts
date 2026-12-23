import { describe, expect, test } from 'vitest';
import { canMoveCards, moveRule, planMove } from './planMove';

test('Richtung eines Zugs', () => {
  expect(planMove('DEV_TEST', 'DEV_TEST')).toBe('none');
  expect(planMove('IMPLEMENTATION', 'DEV_TEST')).toBe('forward');
  expect(planMove('STAGING', 'IMPLEMENTATION')).toBe('backward');
});

describe('moveRule (spiegelt StageRules.checkManualMove)', () => {
  test('Umsetzung → Dev-Test ist ein erlaubter Vorwärtszug ohne Grund', () => {
    expect(moveRule('IMPLEMENTATION', 'DEV_TEST', true)).toEqual({ allowed: true, direction: 'forward', needsReason: false });
  });

  test('Rückschritt ist erlaubt, verlangt aber einen Grund', () => {
    expect(moveRule('DEV_TEST', 'IMPLEMENTATION', true)).toEqual({ allowed: true, direction: 'backward', needsReason: true });
  });

  test('Ziel Freigabe und Entwurf sind nie per Drag möglich', () => {
    expect(moveRule('IMPLEMENTATION', 'APPROVAL', true).allowed).toBe(false);
    expect(moveRule('IMPLEMENTATION', 'DRAFT', true).allowed).toBe(false);
  });

  test('Entwurf und Freigabe lassen sich nicht verlassen', () => {
    expect(moveRule('DRAFT', 'IMPLEMENTATION', true).allowed).toBe(false);
    expect(moveRule('APPROVAL', 'DEV_TEST', true).allowed).toBe(false);
  });

  test('Vorwärts auf Staging und Production sind gesperrt', () => {
    expect(moveRule('DEV_TEST', 'STAGING', true).allowed).toBe(false);
    expect(moveRule('STAGING', 'PRODUCTION', true).allowed).toBe(false);
  });

  test('ohne Schreibrecht im Projekt nur lesbar', () => {
    expect(moveRule('IMPLEMENTATION', 'DEV_TEST', false)).toEqual({
      allowed: false,
      reason: 'Das Board ist für deine Rolle in diesem Projekt nur lesbar.',
    });
  });

  test('Ablegen auf der eigenen Spalte ist ein Nichts', () => {
    expect(moveRule('DEV_TEST', 'DEV_TEST', true)).toEqual({ allowed: true, direction: 'none', needsReason: false });
  });
});

describe('canMoveCards (Projektrollen)', () => {
  test('PO und VIEWER sind lesend, Umsetzungs- und Prüfrollen dürfen verschieben', () => {
    expect(canMoveCards(['PO'])).toBe(false);
    expect(canMoveCards(['VIEWER'])).toBe(false);
    expect(canMoveCards([])).toBe(false);
    expect(canMoveCards(undefined)).toBe(false);
    expect(canMoveCards(['PO', 'DEV'])).toBe(true);
    expect(canMoveCards(['PROJECT_ADMIN'])).toBe(true);
  });
});
