/** Pages reachable from the command palette. Labels match the sidebar; admin pages are hidden for other users. */
export interface CommandItem {
  label: string;
  to: string;
  /** Extra words that also match a search (German synonyms). */
  keywords?: string;
  adminOnly?: boolean;
}

export const COMMAND_ITEMS: CommandItem[] = [
  { label: 'Mein Tag', to: '/' },
  { label: 'Board', to: '/board' },
  { label: 'Zyklen', to: '/zyklen', keywords: 'sprint cycle iteration planung' },
  { label: 'Roadmap', to: '/roadmap', keywords: 'meilenstein milestone zeitleiste planung' },
  { label: 'Posteingang', to: '/posteingang', keywords: 'triage intake neu eingang annehmen ablehnen' },
  { label: 'Freigaben', to: '/freigaben', keywords: 'approval review' },
  { label: 'Abnahmen', to: '/abnahmen', keywords: 'acceptance' },
  { label: 'Neues Feature', to: '/neu/feature', keywords: 'anlegen erstellen' },
  { label: 'Wissensbasis', to: '/wissen', keywords: 'knowledge quellen' },
  { label: 'Suche', to: '/suche', keywords: 'finden durchsuchen search' },
  { label: 'Projekte', to: '/projects' },
  { label: 'API-Tokens', to: '/tokens' },
  { label: 'Fragen /ask', to: '/ask', keywords: 'frage code' },
  { label: 'Versionen', to: '/versionen', keywords: 'release changelog' },
  { label: 'Audit-Log', to: '/audit', keywords: 'protokoll nachweis' },
  { label: 'Benutzer verwalten', to: '/admin/users', adminOnly: true, keywords: 'konten accounts' },
  { label: 'Webhooks', to: '/admin/webhooks', adminOnly: true, keywords: 'webhook ereignis integration signatur' },
  { label: 'Einstellungen', to: '/admin/settings', adminOnly: true, keywords: 'settings ki jira' },
];

/** Case-insensitive match on label and keywords. An empty query keeps every item in its original order. */
export function filterCommands(items: CommandItem[], query: string): CommandItem[] {
  const needle = query.trim().toLowerCase();
  if (!needle) return items;
  return items.filter((item) => `${item.label} ${item.keywords ?? ''}`.toLowerCase().includes(needle));
}
