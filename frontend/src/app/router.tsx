import { createBrowserRouter } from 'react-router';
import { AppLayoutWithCounts } from './AppLayoutWithCounts';
import MyDayPage from '@/pages/MyDayPage';
import NewFeaturePage from '@/pages/NewFeaturePage';
import BoardPage from '@/pages/BoardPage';
import WorkflowBoardPage from '@/pages/WorkflowBoardPage';
import AdminUsersPage from '@/pages/AdminUsersPage';
import AdminSettingsPage from '@/features/settings/AdminSettingsPage';
import ComingSoonPage from '@/pages/ComingSoonPage';
import AcceptancesPage from '@/pages/AcceptancesPage';
import AskCodePage from '@/pages/AskCodePage';
import VersionsPage from '@/pages/VersionsPage';
import ProjectsPage from '@/pages/ProjectsPage';
import TokensPage from '@/pages/TokensPage';
import KnowledgePage from '@/pages/KnowledgePage';
import WorkItemLayout from '@/pages/workitem/WorkItemLayout';
import OverviewTab from '@/pages/workitem/OverviewTab';
import WorkshopTab from '@/pages/workitem/WorkshopTab';
import SpecTab from '@/pages/workitem/SpecTab';
import ReviewTab from '@/pages/workitem/ReviewTab';
import AcceptanceTab from '@/pages/workitem/AcceptanceTab';
import ReleaseTab from '@/pages/workitem/ReleaseTab';
import RetroTab from '@/pages/workitem/RetroTab';
import AuditLogPage from '@/pages/AuditLogPage';
import ComplianceTraceTab from '@/pages/workitem/ComplianceTraceTab';

export const router = createBrowserRouter([
  {
    element: <AppLayoutWithCounts />,
    children: [
      { path: '/', element: <MyDayPage /> },
      { path: '/neu/feature', element: <NewFeaturePage /> },
      { path: '/items/new', element: <NewFeaturePage /> },
      { path: '/neu/incident', element: <ComingSoonPage title="Neues Incident" stage={3} /> },
      { path: '/board', element: <BoardPage /> },
      { path: '/workflows/board', element: <WorkflowBoardPage /> },
      {
        path: '/items/:key',
        element: <WorkItemLayout />,
        children: [
          { index: true, element: <OverviewTab /> },
          { path: 'werkstatt', element: <WorkshopTab /> },
          { path: 'spec', element: <SpecTab /> },
          { path: 'freigabe', element: <ReviewTab /> },
          { path: 'abnahme', element: <AcceptanceTab /> },
          { path: 'release', element: <ReleaseTab /> },
          { path: 'retro', element: <RetroTab /> },
          { path: 'compliance', element: <ComplianceTraceTab /> },
        ],
      },
      { path: '/freigaben', element: <WorkflowBoardPage /> },
      { path: '/abnahmen', element: <AcceptancesPage /> },
      { path: '/wissen', element: <KnowledgePage /> },
      { path: '/projects', element: <ProjectsPage /> },
      { path: '/tokens', element: <TokensPage /> },
      { path: '/code', element: <AskCodePage /> },
      { path: '/ask', element: <AskCodePage /> },
      { path: '/ask-code', element: <AskCodePage /> },
      { path: '/versionen', element: <VersionsPage /> },
      { path: '/versions', element: <VersionsPage /> },
      { path: '/archiv', element: <ComingSoonPage title="Archiv" stage={3} /> },
      { path: '/trends', element: <ComingSoonPage title="Trends" stage={3} /> },
      { path: '/admin/users', element: <AdminUsersPage /> },
      { path: '/admin/settings', element: <AdminSettingsPage /> },
      { path: '/audit', element: <AuditLogPage /> },
    ],
  },
]);
