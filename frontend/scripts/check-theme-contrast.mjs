// Checks the WCAG AA contrast of the theme tokens in src/index.css (text 4.5:1, UI boundaries 3:1).
// Runs after Vitest as part of `npm run test`, because axe does not compute color contrast in jsdom.
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const css = readFileSync(fileURLToPath(new URL('../src/index.css', import.meta.url)), 'utf8');

/** Reads the custom properties of one theme block (`:root` or `.dark`). */
function themeTokens(selector) {
  const start = css.indexOf(`${selector} {`);
  if (start < 0) throw new Error(`Theme block ${selector} not found in index.css`);
  const block = css.slice(start, css.indexOf('}', start));
  return Object.fromEntries([...block.matchAll(/--([a-z-]+):\s*(#[0-9a-fA-F]{6});/g)].map((m) => [m[1], m[2]]));
}

function luminance(hex) {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const v = parseInt(hex.slice(i, i + 2), 16) / 255;
    return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

function contrast(a, b) {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (hi + 0.05) / (lo + 0.05);
}

const pairs = [
  ['foreground', 'background', 4.5],
  ['muted-foreground', 'background', 4.5],
  ['muted-foreground', 'muted', 4.5],
  ['primary-foreground', 'primary', 4.5],
  ['primary', 'background', 4.5],
  ['hint', 'hint-bg', 4.5],
  ['open', 'open-bg', 4.5],
  ['danger', 'danger-bg', 4.5],
  ['success', 'card', 4.5],
  ['input', 'background', 3],
  ['input', 'card', 3],
];

let failures = 0;
for (const [theme, selector] of [['light', ':root'], ['dark', '.dark']]) {
  const tokens = themeTokens(selector);
  for (const [fg, bg, min] of pairs) {
    const ratio = contrast(tokens[fg], tokens[bg]);
    if (ratio < min) {
      failures++;
      console.error(`FAIL ${theme}: ${fg} on ${bg} is ${ratio.toFixed(2)}:1, needs ${min}:1`);
    }
  }
}

if (failures > 0) process.exit(1);
console.log(`Theme contrast OK (${pairs.length * 2} pairs, light and dark).`);
