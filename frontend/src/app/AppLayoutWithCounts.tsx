import { useDemoStatus, useMyDay } from '@/api/hooks';
import { AppLayout } from './AppLayout';
import { usePersona } from './PersonaProvider';

/** Loads the counts only for a signed-in user; AppLayout handles loading and login otherwise. */
export function AppLayoutWithCounts() {
  const { status } = usePersona();
  return status === 'authenticated' ? <CountedLayout /> : <AppLayout />;
}

function CountedLayout() {
  const { data } = useMyDay();
  const { data: demo } = useDemoStatus();
  return (
    <AppLayout
      approvals={data?.tasks?.filter((t) => t.kind === 'APPROVE').length ?? 0}
      scripted={demo?.ai?.scripted ?? false}
    />
  );
}
