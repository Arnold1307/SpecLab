import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { SpecQuestions } from './SpecQuestions';

const ask = vi.fn(async () => ({}));
const answer = vi.fn(async () => ({}));
let role: string | undefined;
let questions: unknown[];

vi.mock('@/api/specPlanApi', () => ({
  useQuestions: () => ({ data: questions, isLoading: false, error: null }),
  useAskQuestion: () => ({ mutateAsync: ask, isPending: false, error: null }),
  useAnswerQuestion: () => ({ mutateAsync: answer, isPending: false, error: null }),
}));
vi.mock('@/app/PersonaProvider', () => ({
  usePersona: () => ({ persona: role ? { id: 'p', name: 'P', role, avatarColor: '#000' } : undefined }),
}));

beforeEach(() => {
  ask.mockClear();
  answer.mockClear();
  role = 'DEV';
  questions = [
    { id: 'q1', specVersionId: 'v2', text: 'Rundung?', askedBy: 'tom', status: 'OPEN', answer: null, answeredBy: null },
    { id: 'q2', specVersionId: 'v2', text: 'Zeitzone?', askedBy: 'tom', status: 'ANSWERED', answer: 'Berlin', answeredBy: 'paul' },
  ];
});

describe('SpecQuestions', () => {
  it('rendersOpenAndAnsweredQuestions', () => {
    render(<SpecQuestions specVersionId="v2" />);
    expect(screen.getByText('Rundung?')).toBeInTheDocument();
    expect(screen.getByText('Offen')).toBeInTheDocument();
    expect(screen.getByText('Zeitzone?')).toBeInTheDocument();
    expect(screen.getByText('Beantwortet')).toBeInTheDocument();
    expect(screen.getByText('Berlin')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Antwort speichern' })).not.toBeInTheDocument();
  });

  it('askFormSubmitsText', async () => {
    render(<SpecQuestions specVersionId="v2" />);
    await userEvent.type(screen.getByRole('textbox', { name: 'Neue Rückfrage' }), 'Wie runden?');
    await userEvent.click(screen.getByRole('button', { name: 'Frage stellen' }));
    expect(ask).toHaveBeenCalledWith('Wie runden?');
  });

  it('QA sieht kein Fragenformular, weil nur die Entwicklung fragt', () => {
    role = 'QA';
    render(<SpecQuestions specVersionId="v2" />);
    expect(screen.queryByRole('textbox', { name: 'Neue Rückfrage' })).not.toBeInTheDocument();
  });

  it('PO sieht das Antwortformular für offene Fragen', () => {
    role = 'PO';
    render(<SpecQuestions specVersionId="v2" />);
    expect(screen.getByRole('button', { name: 'Antwort speichern' })).toBeInTheDocument();
  });
});
