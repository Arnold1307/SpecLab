import axe from 'axe-core';
import { expect } from 'vitest';

export async function expectNoA11yViolations(container: HTMLElement, where: string = 'Component') {
  const result = await axe.run(container, {
    runOnly: {
      type: 'tag',
      values: ['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa'],
    },
    rules: {
      // Color contrast cannot be reliably computed in JSDOM because CSS layout is not rendered
      'color-contrast': { enabled: false },
    },
  });

  const serious = result.violations.filter(
    (v) => v.impact === 'serious' || v.impact === 'critical'
  );

  expect(
    serious,
    `${where} a11y violations: ${serious.map((v) => `${v.id} (${v.help})`).join(', ')}`
  ).toEqual([]);
}
