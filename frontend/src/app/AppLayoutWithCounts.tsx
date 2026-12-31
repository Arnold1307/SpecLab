import { useMyDay } from '@/api/hooks';
import { useActiveProjectId } from '@/app/projectContext';
import { AppLayout } from './AppLayout';
import { usePersona } from '@/app/personaContext';

/** Loads the counts only for a signed-in user; AppLayout handles loading and login otherwise. */
export function AppLayoutWithCounts() {
  const { status } = usePersona();
  return status === 'authenticated' ? <CountedLayout /> : <AppLayout />;
}

function CountedLayout() {
  const counterProjectId = useActiveProjectId();
  const { data } = useMyDay(counterProjectId);
  return <AppLayout approvals={data?.tasks?.filter((t) => t.kind === 'APPROVE').length ?? 0} />;
}
