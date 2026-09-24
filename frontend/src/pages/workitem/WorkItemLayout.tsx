import { Outlet } from 'react-router';

export default function WorkItemLayout() {
  return (
    <div>
      <h1>WorkItem</h1>
      <Outlet />
    </div>
  );
}
