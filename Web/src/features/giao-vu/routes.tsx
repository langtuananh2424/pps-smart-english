import type { RouteObject } from 'react-router'
import { RequirePermission } from '../admin/guards'
import { ClassCreatePage, ClassEditPage } from './ClassFormPage'
import { ClassDetailPage } from './ClassDetailPage'
import { ClassesPage } from './ClassesPage'
import { GiaoVuShell } from './GiaoVuShell'
import { HistoryPage } from './HistoryPage'
import { LagPage } from './LagPage'
import { SettingsPage } from './SettingsPage'
import { SchedulePage } from './SchedulePage'
import { StaffPage } from './StaffPage'
import { TeachersPage } from './TeachersPage'
import { TutoringPage } from './TutoringPage'
import { WaitingPage } from './WaitingPage'

/** Khu giáo vụ (#59, #60, D-180): shell riêng; mọi route con cần class.manage (API cũng kiểm lại). */
export const giaoVuRoutes: RouteObject = {
  path: '/giao-vu',
  element: <GiaoVuShell />,
  children: [
    {
      element: <RequirePermission any={['class.manage']} />,
      children: [
        { index: true, element: <WaitingPage /> },
        { path: 'lop', element: <ClassesPage /> },
        { path: 'lop/moi', element: <ClassCreatePage /> },
        { path: 'lop/:id', element: <ClassDetailPage /> },
        { path: 'lop/:id/sua', element: <ClassEditPage /> },
        { path: 'lop/:id/phan-cong', element: <StaffPage /> },
        { path: 'lop/:id/kem', element: <TutoringPage /> },
        { path: 'lop/:id/hoc-vien/:userId/lich-su', element: <HistoryPage /> },
        { path: 'lich', element: <SchedulePage /> },
        { path: 'giao-vien', element: <TeachersPage /> },
        { path: 'nguong', element: <LagPage /> },
        { path: 'cai-dat', element: <SettingsPage /> },
      ],
    },
  ],
}
