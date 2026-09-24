import { useMyDay } from '@/api/hooks';
import { AppLayout } from './AppLayout';

export function AppLayoutWithCounts() {
  const { data } = useMyDay();
  return <AppLayout approvals={data?.tasks.filter((t) => t.kind === 'APPROVE').length ?? 0} />;
}
