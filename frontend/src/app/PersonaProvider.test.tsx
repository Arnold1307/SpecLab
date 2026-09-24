import { render, screen, waitFor } from '@testing-library/react';
import { PersonaProvider, usePersona, getPersonaId } from './PersonaProvider';

const personas = [
  { id: 'lena', name: 'Lena', role: 'RE', avatarColor: '#4f46e5' },
  { id: 'tom', name: 'Tom', role: 'DEV', avatarColor: '#0891b2' },
];

function Show() {
  const { persona } = usePersona();
  return <p>aktiv: {persona?.name ?? '-'}</p>;
}

beforeEach(() => {
  localStorage.clear();
  vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(personas), { status: 200 })));
});

test('fällt ohne gespeicherte Person auf Lena zurück', async () => {
  render(<PersonaProvider><Show /></PersonaProvider>);
  await waitFor(() => expect(screen.getByText('aktiv: Lena')).toBeInTheDocument());
  expect(getPersonaId()).toBe('lena');
});

test('ersetzt eine veraltete Person aus dem localStorage durch Lena', async () => {
  localStorage.setItem('speclab.persona', 'gibtsnicht');
  render(<PersonaProvider><Show /></PersonaProvider>);
  await waitFor(() => expect(screen.getByText('aktiv: Lena')).toBeInTheDocument());
  expect(localStorage.getItem('speclab.persona')).toBe('lena');
});

test('übernimmt eine gültige gespeicherte Person', async () => {
  localStorage.setItem('speclab.persona', 'tom');
  render(<PersonaProvider><Show /></PersonaProvider>);
  await waitFor(() => expect(screen.getByText('aktiv: Tom')).toBeInTheDocument());
});
