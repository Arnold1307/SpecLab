import type { ComponentType } from 'react';
import { createBrowserRouter } from 'react-router';
import { AppLayoutWithCounts } from './AppLayoutWithCounts';
import { RouteErrorPage } from './RouteErrorPage';

// Each page is its own chunk: the first paint only loads the shell and the page that is visited.
// The Vite build warned about a single 960 kB bundle before this split.
function page(load: () => Promise<{ default: ComponentType }>) {
  return async () => ({ Component: (await load()).default });
}

function comingSoon(title: string) {
  return page(() => import('@/pages/ComingSoonPage').then((m) => ({ default: () => <m.default title={title} stage={3} /> })));
}

export const router = createBrowserRouter([
  {
    element: <AppLayoutWithCounts />,
    errorElement: <RouteErrorPage />,
    children: [
      { path: '/', lazy: page(() => import('@/pages/MyDayPage')) },
      { path: '/neu/feature', lazy: page(() => import('@/pages/NewFeaturePage')) },
      { path: '/items/new', lazy: page(() => import('@/pages/NewFeaturePage')) },
      { path: '/neu/incident', lazy: comingSoon('Neues Incident') },
      { path: '/board', lazy: page(() => import('@/pages/BoardPage')) },
      { path: '/posteingang', lazy: page(() => import('@/pages/TriagePage')) },
      { path: '/zyklen', lazy: page(() => import('@/pages/CyclesPage')) },
      { path: '/roadmap', lazy: page(() => import('@/pages/RoadmapPage')) },
      { path: '/workflows/board', lazy: page(() => import('@/pages/WorkflowBoardPage')) },
      {
        path: '/items/:key',
        lazy: page(() => import('@/pages/workitem/WorkItemLayout')),
        children: [
          { index: true, lazy: page(() => import('@/pages/workitem/OverviewTab')) },
          { path: 'werkstatt', lazy: page(() => import('@/pages/workitem/WorkshopTab')) },
          { path: 'spec', lazy: page(() => import('@/pages/workitem/SpecTab')) },
          { path: 'freigabe', lazy: page(() => import('@/pages/workitem/ReviewTab')) },
          { path: 'abnahme', lazy: page(() => import('@/pages/workitem/AcceptanceTab')) },
          { path: 'release', lazy: page(() => import('@/pages/workitem/ReleaseTab')) },
          { path: 'retro', lazy: page(() => import('@/pages/workitem/RetroTab')) },
          { path: 'compliance', lazy: page(() => import('@/pages/workitem/ComplianceTraceTab')) },
        ],
      },
      { path: '/freigaben', lazy: page(() => import('@/pages/WorkflowBoardPage')) },
      { path: '/abnahmen', lazy: page(() => import('@/pages/AcceptancesPage')) },
      { path: '/wissen', lazy: page(() => import('@/pages/KnowledgePage')) },
      { path: '/suche', lazy: page(() => import('@/pages/SearchPage')) },
      { path: '/projects', lazy: page(() => import('@/pages/ProjectsPage')) },
      { path: '/tokens', lazy: page(() => import('@/pages/TokensPage')) },
      { path: '/code', lazy: page(() => import('@/pages/AskCodePage')) },
      { path: '/ask', lazy: page(() => import('@/pages/AskCodePage')) },
      { path: '/ask-code', lazy: page(() => import('@/pages/AskCodePage')) },
      { path: '/versionen', lazy: page(() => import('@/pages/VersionsPage')) },
      { path: '/versions', lazy: page(() => import('@/pages/VersionsPage')) },
      { path: '/archiv', lazy: page(() => import('@/pages/ArchivePage')) },
      { path: '/trends', lazy: comingSoon('Trends') },
      { path: '/admin/users', lazy: page(() => import('@/pages/AdminUsersPage')) },
      { path: '/admin/webhooks', lazy: page(() => import('@/pages/WebhooksPage')) },
      { path: '/admin/settings', lazy: page(() => import('@/features/settings/AdminSettingsPage')) },
      { path: '/audit', lazy: page(() => import('@/pages/AuditLogPage')) },
    ],
  },
]);
