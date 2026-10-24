import { createContext, useContext } from 'react';
import type { AuthStatus, Persona } from './PersonaProvider';

// Context and hooks live apart from the provider component, so the provider file exports only components.
export type PersonaContextValue = {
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

export const PersonaContext = createContext<PersonaContextValue>({
  status: 'loading',
  personaId: '',
  username: '',
  admin: false,
  persona: undefined,
  login: async () => {},
  logout: async () => {},
});


export const usePersona = () => useContext(PersonaContext);
