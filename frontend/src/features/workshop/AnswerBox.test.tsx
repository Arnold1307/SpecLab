import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { AnswerBox } from './AnswerBox';

describe('AnswerBox', () => {
  it('übernimmt die KI-Empfehlung in das Antwortfeld', async () => {
    const user = userEvent.setup();
    render(<AnswerBox choices={['a']} disabled={false} recommendation="3 Versuche" onAnswer={vi.fn()} />);
    await user.click(screen.getByRole('button', { name: 'Empfehlung übernehmen' }));
    expect(screen.getByLabelText('Eigene Antwort')).toHaveValue('3 Versuche');
  });

  it('zeigt keine Übernahme-Schaltfläche ohne Empfehlung', () => {
    render(<AnswerBox choices={[]} disabled={false} recommendation={null} onAnswer={vi.fn()} />);
    expect(screen.queryByRole('button', { name: 'Empfehlung übernehmen' })).toBeNull();
  });
});
