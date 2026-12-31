import { describe, it, expect, vi, beforeEach } from 'vitest';
import { act, fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { CommandPalette } from './CommandPalette';
import { filterCommands, COMMAND_ITEMS } from './commandItems';

const personaState = vi.hoisted(() => ({ admin: true }));
vi.mock('@/app/personaContext', () => ({ usePersona: () => ({ admin: personaState.admin }) }));

function Where() {
  return <p data-testid="where">{useLocation().pathname}</p>;
}

function renderPalette() {
  return render(
    <MemoryRouter initialEntries={['/']}>
      <CommandPalette />
      <Routes>
        <Route path="*" element={<Where />} />
      </Routes>
    </MemoryRouter>,
  );
}

function openWithShortcut() {
  fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
}

describe('CommandPalette', () => {
  beforeEach(() => {
    personaState.admin = true;
  });

  it('opens with Strg+K and closes with Escape', async () => {
    renderPalette();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    act(() => openWithShortcut());
    expect(await screen.findByRole('dialog')).toBeInTheDocument();

    await userEvent.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('restores focus to previously active element on close', async () => {
    render(
      <MemoryRouter initialEntries={['/']}>
        <button data-testid="trigger-btn">Aktion</button>
        <CommandPalette />
      </MemoryRouter>,
    );
    const btn = screen.getByTestId('trigger-btn');
    btn.focus();
    expect(document.activeElement).toBe(btn);

    act(() => openWithShortcut());
    expect(await screen.findByRole('dialog')).toBeInTheDocument();

    await userEvent.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    await vi.waitFor(() => expect(document.activeElement).toBe(btn));
  });

  it('filters the pages by typed text and opens the chosen one with Enter', async () => {
    renderPalette();
    act(() => openWithShortcut());
    const input = await screen.findByRole('textbox', { name: 'Befehl suchen' });

    await userEvent.type(input, 'board');
    const list = screen.getByRole('listbox', { name: 'Befehle' });
    expect(within(list).getAllByRole('option')).toHaveLength(1);

    await userEvent.keyboard('{Enter}');
    expect(screen.getByTestId('where')).toHaveTextContent('/board');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('moves the selection with the arrow keys before Enter', async () => {
    renderPalette();
    act(() => openWithShortcut());
    await screen.findByRole('textbox', { name: 'Befehl suchen' });

    await userEvent.keyboard('{ArrowDown}{Enter}');
    expect(screen.getByTestId('where')).toHaveTextContent('/board');
  });

  it('hides admin pages from users who are not admins', async () => {
    personaState.admin = false;
    renderPalette();
    act(() => openWithShortcut());

    const list = await screen.findByRole('listbox', { name: 'Befehle' });
    expect(within(list).queryByText('Einstellungen')).not.toBeInTheDocument();
    expect(within(list).getByText('Board')).toBeInTheDocument();
  });

  it('says so when no page matches', async () => {
    renderPalette();
    act(() => openWithShortcut());
    await userEvent.type(await screen.findByRole('textbox', { name: 'Befehl suchen' }), 'gibtsnicht');
    expect(screen.getByText(/Kein Befehl passt zu/)).toBeInTheDocument();
  });
});

describe('filterCommands', () => {
  it('keeps the original order for an empty query and matches keywords too', () => {
    expect(filterCommands(COMMAND_ITEMS, '')).toEqual(COMMAND_ITEMS);
    expect(filterCommands(COMMAND_ITEMS, 'finden').map((i) => i.to)).toEqual(['/suche']);
  });
});

describe('Einzeltaste C', () => {
  it('öffnet das neue Feature, außer wenn gerade ein Feld Text erhält', () => {
    renderPalette();
    fireEvent.keyDown(window, { key: 'c' });
    expect(screen.getByTestId('where')).toHaveTextContent('/neu/feature');
  });

  it('reagiert nicht, solange in einem Eingabefeld getippt wird', () => {
    render(
      <MemoryRouter initialEntries={['/']}>
        <CommandPalette />
        <input aria-label="Text" />
        <Routes>
          <Route path="*" element={<Where />} />
        </Routes>
      </MemoryRouter>,
    );
    const input = screen.getByLabelText('Text');
    input.focus();
    fireEvent.keyDown(input, { key: 'c' });
    expect(screen.getByTestId('where')).toHaveTextContent('/');
  });
});

describe('Zuletzt geöffnet', () => {
  it('zeigt zuletzt geöffnete Tickets vor den Seiten', () => {
    window.localStorage.setItem('speclab.recentItems', JSON.stringify([{ key: 'PROJ-9', title: 'Exportfehler' }]));
    renderPalette();
    act(() => openWithShortcut());
    const list = screen.getByRole('listbox', { name: 'Befehle' });
    expect(within(list).getAllByRole('option')[0]).toHaveTextContent('PROJ-9 · Exportfehler');
    window.localStorage.clear();
  });
});
