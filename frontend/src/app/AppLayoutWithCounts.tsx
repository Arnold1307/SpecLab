import { useDemoStatus, useMyDay } from '@/api/hooks';
import { AppLayout } from './AppLayout';

export function AppLayoutWithCounts() {
  const { data } = useMyDay();
  const { data: demo } = useDemoStatus();
  return (
    <AppLayout
      approvals={data?.tasks?.filter((t) => t.kind === 'APPROVE').length ?? 0}
      scripted={demo?.ai?.scripted ?? false}
    />
  );
}
