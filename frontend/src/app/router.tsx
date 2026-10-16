import { createBrowserRouter } from 'react-router';
import { AppLayoutWithCounts } from './AppLayoutWithCounts';
import MyDayPage from '@/pages/MyDayPage';
import NewFeaturePage from '@/pages/NewFeaturePage';
import BoardPage from '@/pages/BoardPage';
import WorkflowBoardPage from '@/pages/WorkflowBoardPage';
import DemoPage from '@/pages/DemoPage';
import ComingSoonPage from '@/pages/ComingSoonPage';
import WorkItemLayout from '@/pages/workitem/WorkItemLayout';
import OverviewTab from '@/pages/workitem/OverviewTab';
import WorkshopTab from '@/pages/workitem/WorkshopTab';
import SpecTab from '@/pages/workitem/SpecTab';
import ReviewTab from '@/pages/workitem/ReviewTab';

export const router = createBrowserRouter([
  {
    element: <AppLayoutWithCounts />,
    children: [
      { path: '/', element: <MyDayPage /> },
      { path: '/neu/feature', element: <NewFeaturePage /> },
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
        ],
      },
      { path: '/freigaben', element: <WorkflowBoardPage /> },
      { path: '/abnahmen', element: <ComingSoonPage title="Abnahmen" stage={2} /> },
      { path: '/code', element: <ComingSoonPage title="Frag den Code" stage={2} /> },
      { path: '/versionen', element: <ComingSoonPage title="Versionen" stage={2} /> },
      { path: '/archiv', element: <ComingSoonPage title="Archiv" stage={3} /> },
      { path: '/trends', element: <ComingSoonPage title="Trends" stage={3} /> },
      { path: '/demo', element: <DemoPage /> },
    ],
  },
]);
