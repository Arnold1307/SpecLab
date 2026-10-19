import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { UNAUTHORIZED_EVENT, apiFetch } from '@/api/client';
import { toApiError } from '@/api/problem';

export type Role = 'RE' | 'DEV' | 'QA' | 'PO' | 'BA';
export type Persona = { id: string; name: string; role: Role; avatarColor: string };

/** Answer of GET /api/auth/me and POST /api/auth/login. */
type Me = { personaId: string; username: string; admin: boolean; auditor?: boolean };

export type AuthStatus = 'loading' | 'anonymous' | 'authenticated';

type Ctx = {
  status: AuthStatus;
  personaId: string;
  username: string;
  admin: boolean;
  auditor?: boolean;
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
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<AuthStatus>('loading');
  const [me, setMe] = useState<Me | null>(null);
  const [personas, setPersonas] = useState<Persona[]>([]);

  const signIn = useCallback((next: Me) => {
    setMe(next);
    setStatus('authenticated');
    // Plain fetch, not apiFetch: a 401 here must not fire the unauthorized event, which would
    // re-check /api/auth/me, sign in again and fetch the personas again (endless loop).
    fetch('/api/personas')
      .then(async (r) => (r.ok ? ((await r.json()) as Persona[]) : []))
      .then((list) => setPersonas(Array.isArray(list) ? list : []))
      .catch(() => setPersonas([]));
  }, []);

  /** Every way to become anonymous goes through here, so no cached data of the old identity survives. */
  const signOut = useCallback(() => {
    queryClient.clear();
    setMe(null);
    setPersonas([]);
    setStatus('anonymous');
  }, [queryClient]);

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
    // A new identity starts with an empty cache; nothing from before the login is served.
    queryClient.clear();
    signIn(body as Me);
  }, [queryClient, signIn]);

  /** Signs out only once the server has ended the session; otherwise throws and stays signed in. */
  const logout = useCallback(async () => {
    const res = await apiFetch('/api/auth/logout', { method: 'POST' });
    if (!res.ok) throw toApiError(res, await readJson(res));
    signOut();
  }, [signOut]);

  const value = useMemo<Ctx>(() => ({
    status,
    personaId: me?.personaId ?? '',
    username: me?.username ?? '',
    admin: me?.admin ?? false,
    auditor: me?.auditor ?? false,
    persona: me ? personas.find((p) => p.id === me.personaId) : undefined,
    login,
    logout,
  }), [status, me, personas, login, logout]);

  return <PersonaContext.Provider value={value}>{children}</PersonaContext.Provider>;
}

export const usePersona = () => useContext(PersonaContext);

export const ROLE_LABEL: Record<Role, string> = { RE: 'RE', DEV: 'Dev', QA: 'QA', PO: 'PO', BA: 'BA' };
