import { NavLink, Outlet, useOutletContext, useParams } from 'react-router';
import { useWorkItem } from '@/api/hooks';
import type { Stage, WorkItemView } from '@/api/types';
import { StagePath } from '@/shared/StagePath';
import { ErrorNote } from '@/shared/ErrorNote';
import { Skeleton } from '@/components/ui/skeleton';

export const useItemContext = () => useOutletContext<{ item: WorkItemView }>();

const TABS = [
  ['', 'Überblick'],
  ['werkstatt', 'Werkstatt'],
  ['spec', 'Spec'],
  ['freigabe', 'Freigabe'],
] as const;

export default function WorkItemLayout() {
  const { key = '' } = useParams();
  const { data: item, error } = useWorkItem(key);
  if (error) return <ErrorNote error={error as Error} />;
  if (!item) return <Skeleton className="h-24 w-full" />;
  return (
    <div className="mx-auto max-w-7xl space-y-4">
      <header className="space-y-2">
        <p className="text-sm text-muted-foreground">
          {item.key} · JIRA: {item.ticketStatus}
        </p>
        <h1 className="text-2xl font-semibold">{item.title}</h1>
        <StagePath stage={item.stage as Stage} />
      </header>
      <nav aria-label="Bereiche des Features" className="flex gap-1 border-b border-border">
        {TABS.map(([path, label]) => (
          <NavLink
            key={path}
            to={path ? `/items/${key}/${path}` : `/items/${key}`}
            end
            className={({ isActive }) =>
              `-mb-px border-b-2 px-4 py-2 text-sm ${
                isActive
                  ? 'border-primary font-medium text-primary'
                  : 'border-transparent text-muted-foreground hover:text-foreground'
              }`
            }
          >
            {label}
          </NavLink>
        ))}
      </nav>
      <Outlet context={{ item }} />
    </div>
  );
}
