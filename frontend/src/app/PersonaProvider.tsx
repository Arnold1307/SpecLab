import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { UNAUTHORIZED_EVENT, apiFetch } from '@/api/client';
import { toApiError } from '@/api/problem';

export type Role = 'RE' | 'DEV' | 'QA' | 'PO';
export type Persona = { id: string; name: string; role: Role; avatarColor: string };

/** Answer of GET /api/auth/me and POST /api/auth/login. */
type Me = { personaId: string; username: string; admin: boolean };

export type AuthStatus = 'loading' | 'anonymous' | 'authenticated';

type Ctx = {
  status: AuthStatus;
  personaId: string;
  username: string;
  admin: boolean;
  /** Persona record of the signed-in user (name, role, colour). */
  persona: Persona | undefined;
  login: (username: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
};

const PersonaContext = createContext<Ctx>({
  status: 'loading',
  personaId: '',
  username: '',
  admin: false,
  persona: undefined,
  login: async () => {},
  logout: async () => {},
});

async function readJson(res: Response): Promise<unknown> {
  try { return await res.json(); } catch { return null; }
}

/** Session-based identity: who is signed in comes from the server, never from the client. */
export function PersonaProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>('loading');
  const [me, setMe] = useState<Me | null>(null);
  const [personas, setPersonas] = useState<Persona[]>([]);

  const signIn = useCallback((next: Me) => {
    setMe(next);
    setStatus('authenticated');
    apiFetch('/api/personas')
      .then(async (r) => (r.ok ? ((await r.json()) as Persona[]) : []))
      .then((list) => setPersonas(Array.isArray(list) ? list : []))
      .catch(() => setPersonas([]));
  }, []);

  const signOut = useCallback(() => {
    setMe(null);
    setPersonas([]);
    setStatus('anonymous');
  }, []);

  const checkSession = useCallback(async () => {
    try {
      const res = await fetch('/api/auth/me');
      if (res.ok) signIn((await res.json()) as Me);
      else signOut();
    } catch {
      signOut();
    }
  }, [signIn, signOut]);

  useEffect(() => {
    void checkSession();
    const onUnauthorized = () => { void checkSession(); };
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
  }, [checkSession]);

  const login = useCallback(async (username: string, password: string) => {
    const res = await apiFetch('/api/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password }),
    });
    const body = await readJson(res);
    if (!res.ok) throw toApiError(res, body);
    signIn(body as Me);
  }, [signIn]);

  const logout = useCallback(async () => {
    try {
      await apiFetch('/api/auth/logout', { method: 'POST' });
    } finally {
      signOut();
    }
  }, [signOut]);

  const value = useMemo<Ctx>(() => ({
    status,
    personaId: me?.personaId ?? '',
    username: me?.username ?? '',
    admin: me?.admin ?? false,
    persona: me ? personas.find((p) => p.id === me.personaId) : undefined,
    login,
    logout,
  }), [status, me, personas, login, logout]);

  return <PersonaContext.Provider value={value}>{children}</PersonaContext.Provider>;
}

export const usePersona = () => useContext(PersonaContext);

export const ROLE_LABEL: Record<Role, string> = { RE: 'RE', DEV: 'Dev', QA: 'QA', PO: 'PO' };
