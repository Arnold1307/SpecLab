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
  {\n    element: <AppLayoutWithCounts />,\n    children: [\n      { path: '/', element: <MyDayPage /> },\n      { path: '/neu/feature', element: <NewFeaturePage /> },\n      { path: '/neu/incident', element: <ComingSoonPage title=\"Neues Incident\" stage={3} /> },\n      { path: '/board', element: <BoardPage /> },\n      { path: '/workflows/board', element: <WorkflowBoardPage /> },\n      {\n        path: '/items/:key',\n        element: <WorkItemLayout />,\n        children: [\n          { index: true, element: <OverviewTab /> },\n          { path: 'werkstatt', element: <WorkshopTab /> },\n          { path: 'spec', element: <SpecTab /> },\n          { path: 'freigabe', element: <ReviewTab /> },\n        ],\n      },\n      { path: '/freigaben', element: <WorkflowBoardPage /> },\n      { path: '/abnahmen', element: <ComingSoonPage title=\"Abnahmen\" stage={2} /> },\n      { path: '/code', element: <ComingSoonPage title=\"Frag den Code\" stage={2} /> },\n      { path: '/versionen', element: <ComingSoonPage title=\"Versionen\" stage={2} /> },\n      { path: '/archiv', element: <ComingSoonPage title=\"Archiv\" stage={3} /> },\n      { path: '/trends', element: <ComingSoonPage title=\"Trends\" stage={3} /> },\n      { path: '/demo', element: <DemoPage /> },\n    ],\n  },\n]);
