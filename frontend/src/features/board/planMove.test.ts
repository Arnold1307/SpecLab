import { planMove } from './planMove';

test('Richtung eines Zugs', () => {
  expect(planMove('DEV_TEST', 'DEV_TEST')).toBe('none');
  expect(planMove('IMPLEMENTATION', 'DEV_TEST')).toBe('forward');
  expect(planMove('STAGING', 'IMPLEMENTATION')).toBe('backward');
});
