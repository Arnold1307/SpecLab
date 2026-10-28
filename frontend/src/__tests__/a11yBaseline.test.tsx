import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { Dialog, DialogContent, DialogTitle } from '@/components/ui/dialog';
import { expectNoA11yViolations } from './a11y';

// Theme contrast is checked by scripts/check-theme-contrast.mjs (part of `npm run test`).
describe('dialog accessibility', () => {
  it('names the close button in German and has no serious violations', async () => {
    render(
      <Dialog open>
        <DialogContent>
          <DialogTitle>Einstellungen</DialogTitle>
        </DialogContent>
      </Dialog>,
    );
    expect(await screen.findByRole('button', { name: 'Schließen' })).toBeInTheDocument();
    await expectNoA11yViolations(document.body, 'Dialog');
  });
});
