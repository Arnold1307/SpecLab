import { useEffect, useRef, useState, type KeyboardEvent } from 'react';
import { useNavigate } from 'react-router';
import { usePersona } from '@/app/personaContext';
import { COMMAND_ITEMS, filterCommands, type CommandItem } from '@/app/commandItems';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { readRecentItems } from '@/app/recentItems';

function isTypingTarget(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false;
  return target.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName);
}

/**
 * Keyboard navigation to any page: Strg/Cmd+K toggles it, arrow keys move, Enter opens, Escape closes.
 * Mounted once in the app shell, so the shortcut works on every page.
 */
export function CommandPalette() {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [active, setActive] = useState(0);
  const previousActiveElement = useRef<HTMLElement | null>(null);
  const navigate = useNavigate();
  const { admin } = usePersona();

  function close() {
    setOpen(false);
    setQuery('');
    setActive(0);
    const trigger = previousActiveElement.current;
    if (trigger && typeof trigger.focus === 'function') {
      setTimeout(() => trigger.focus(), 0);
    }
    previousActiveElement.current = null;
  }

  useEffect(() => {
    function onShortcut(e: globalThis.KeyboardEvent) {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        if (open) {
          close();
        } else {
          previousActiveElement.current = document.activeElement instanceof HTMLElement ? document.activeElement : null;
          setOpen(true);
        }
      }
    }
    function onSingleKey(e: globalThis.KeyboardEvent) {
      // Einzeltaste "c" legt ein neues Feature an, wie in Linear. Nur außerhalb von Eingabefeldern und ohne Modifier.
      if (e.key !== 'c' || e.ctrlKey || e.metaKey || e.altKey || open || isTypingTarget(e.target)) return;
      e.preventDefault();
      navigate('/neu/feature');
    }
    window.addEventListener('keydown', onShortcut);
    window.addEventListener('keydown', onSingleKey);
    return () => {
      window.removeEventListener('keydown', onShortcut);
      window.removeEventListener('keydown', onSingleKey);
    };
    // close() only uses state setters and a ref, so capturing it per `open` value is safe.
  }, [open, navigate]);

  // Zuletzt geöffnete Tickets stehen vor den Seiten, solange nichts gesucht wird.
  const recent: CommandItem[] = open
    ? readRecentItems().map((r) => ({ label: `${r.key} · ${r.title}`, to: `/items/${r.key}`, keywords: r.key }))
    : [];
  const items = [
    ...filterCommands(recent, query),
    ...filterCommands(COMMAND_ITEMS.filter((item) => !item.adminOnly || admin), query),
  ];

  function choose(item: CommandItem) {
    close();
    navigate(item.to);
  }

  function onKeyDown(e: KeyboardEvent<HTMLInputElement>) {
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      setActive((i) => Math.min(i + 1, items.length - 1));
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      setActive((i) => Math.max(i - 1, 0));
    } else if (e.key === 'Enter' && items[active]) {
      e.preventDefault();
      choose(items[active]);
    }
  }

  return (
    <Dialog open={open} onOpenChange={(next) => (next ? setOpen(true) : close())}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>Befehle</DialogTitle>
          <DialogDescription>Seite öffnen. Mit Strg oder Cmd und K ein- und ausblenden.</DialogDescription>
        </DialogHeader>
        <Input
          aria-label="Befehl suchen"
          autoFocus
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
            setActive(0);
          }}
          onKeyDown={onKeyDown}
          aria-controls="command-list"
        />
        <ul id="command-list" role="listbox" aria-label="Befehle" className="max-h-72 overflow-auto">
          {items.map((item, index) => (
            <li
              key={item.to}
              role="option"
              aria-selected={index === active}
              onMouseEnter={() => setActive(index)}
              onClick={() => choose(item)}
              className={`cursor-pointer rounded px-3 py-2 text-sm ${index === active ? 'bg-muted font-medium' : ''}`}
            >
              {item.label}
            </li>
          ))}
        </ul>
        {items.length === 0 && <p className="text-sm text-muted-foreground">Kein Befehl passt zu „{query}“.</p>}
        <p className="border-t border-border pt-2 text-xs text-muted-foreground">
          <kbd className="rounded border px-1">C</kbd> neues Feature · <kbd className="rounded border px-1">Strg</kbd>+<kbd className="rounded border px-1">K</kbd> Befehle
        </p>
      </DialogContent>
    </Dialog>
  );
}
