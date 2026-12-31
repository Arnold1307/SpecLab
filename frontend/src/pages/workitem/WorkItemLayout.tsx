import { useEffect } from 'react';
import { SubIssuesPanel } from '@/features/subissues/SubIssuesPanel';
import { NavLink, Outlet, useOutletContext, useParams } from 'react-router';
import { rememberItem } from '@/app/recentItems';
import { useWorkItem } from '@/api/hooks';
import type { WorkItemView } from '@/api/types';
import { StagePath } from '@/shared/StagePath';
import { ErrorNote } from '@/shared/ErrorNote';
import { usePersona } from '@/app/personaContext';

const TABS = [
  { to: '', label: 'Überblick', end: true },
  { to: 'werkstatt', label: 'Werkstatt' },
  { to: 'spec', label: 'Spec' },
  { to: 'freigabe', label: 'Freigabe' },
  { to: 'abnahme', label: 'Abnahme' },
  { to: 'release', label: 'Release' },
  { to: 'retro', label: 'Retro' },
  { to: 'compliance', label: 'Compliance & Trace' },
];

export default function WorkItemLayout() {
  const { key = '' } = useParams();
  const { admin, auditor } = usePersona();
  const { data: item, error } = useWorkItem(key);
  const itemKey = item?.key;
  const itemTitle = item?.title;
  useEffect(() => {
    if (itemKey && itemTitle) rememberItem({ key: itemKey, title: itemTitle });
  }, [itemKey, itemTitle]);
  if (error) return <ErrorNote error={error as never} />;
  if (!item) return null;

  return (
    <div className="space-y-4">
      <header className="space-y-2">
        <div className="space-y-1">
          <p className="flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
            <span className="font-mono">{item.key}</span>
            {item.ticketStatus && (
              <span
                className="rounded border border-border px-1.5 py-0.5 text-xs"
                title="Status des Tickets im Jira-System"
              >
                Jira: {item.ticketStatus}
              </span>
            )}
          </p>
          <h1 className="text-2xl font-semibold">{item.title}</h1>
        </div>
        <StagePath stage={item.stage} />
      </header>
      <SubIssuesPanel itemKey={item.key} />
      <nav aria-label="Bereiche des Features" className="flex gap-1 border-b border-border">
        {TABS.filter(t => t.to !== 'compliance' || admin || auditor).map((t) => (
          <NavLink
            key={t.to}
            to={t.to}
            end={t.end}
            className={({ isActive }) =>
              `border-b-2 px-3 py-2 text-sm font-medium ${isActive ? 'border-primary text-primary' : 'border-transparent text-muted-foreground hover:text-foreground'}`
            }
          >
            {t.label}
          </NavLink>
        ))}
      </nav>
      <Outlet key={item.id ?? item.key} context={{ item }} />
    </div>
  );
}

// eslint-disable-next-line react-refresh/only-export-components
export const useItemContext = () => useOutletContext<{ item: WorkItemView }>();
