import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';

export type Role = 'RE' | 'DEV' | 'QA' | 'PO';
export type Persona = { id: string; name: string; role: Role; avatarColor: string };

const KEY = 'speclab.persona';
const FALLBACK = 'lena';
let currentId = FALLBACK;

/** Für den API-Client: aktuelle Persona-ID (auch außerhalb von React). */
export function getPersonaId(): string {
  return currentId;
}

function readStored(): string | null {
  try { return localStorage.getItem(KEY); } catch { return null; }
}
function store(id: string) {
  try { localStorage.setItem(KEY, id); } catch { /* privates Fenster: egal */ }
}

type Ctx = { persona: Persona | undefined; personas: Persona[]; setPersonaId: (id: string) => void };
const PersonaContext = createContext<Ctx>({ persona: undefined, personas: [], setPersonaId: () => {} });

export function PersonaProvider({ children, onChange }: { children: ReactNode; onChange?: () => void }) {
  const [personas, setPersonas] = useState<Persona[]>([]);
  const [id, setId] = useState<string>(readStored() ?? FALLBACK);

  useEffect(() => {
    fetch('/api/personas').then((r) => r.json()).then((list: Persona[]) => {
      setPersonas(list);
      const valid = list.some((p) => p.id === id) ? id : FALLBACK;
      currentId = valid;
      setId(valid);
      store(valid);
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const setPersonaId = useCallback((next: string) => {
    currentId = next;
    store(next);
    setId(next);
    onChange?.();
  }, [onChange]);

  const value = useMemo(() => ({ persona: personas.find((p) => p.id === id), personas, setPersonaId }), [personas, id, setPersonaId]);
  return <PersonaContext.Provider value={value}>{children}</PersonaContext.Provider>;
}

export const usePersona = () => useContext(PersonaContext);

export const ROLE_LABEL: Record<Role, string> = { RE: 'RE', DEV: 'Dev', QA: 'QA', PO: 'PO' };
