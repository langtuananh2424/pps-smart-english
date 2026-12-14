import type { RouteObject } from 'react-router'
import { RequirePermission } from '../admin/guards'
import { StaffSecurityPage } from '../security/StaffSecurityPage'
import { ClassCreatePage, ClassEditPage } from './ClassFormPage'
import { ClassDetailPage } from './ClassDetailPage'
import { ClassesPage } from './ClassesPage'
import { GiaoVuShell } from './GiaoVuShell'
import { HistoryPage } from './HistoryPage'
import { LagPage } from './LagPage'
import { ProvisionPage } from './provision/ProvisionPage'
import { SettingsPage } from './SettingsPage'
import { SchedulePage } from './SchedulePage'
import { StaffPage } from './StaffPage'
import { TeachersPage } from './TeachersPage'
import { TutoringPage } from './TutoringPage'
import { WaitingPage } from './WaitingPage'

/** Khu giáo vụ (#59, #60, D-180): shell riêng; route con cần class.manage, riêng nhập học viên cần student.provision (API cũng kiểm lại). */
export const giaoVuRoutes: RouteObject = {
  path: '/giao-vu',
  element: <GiaoVuShell />,
  children: [
    { element: <RequirePermission any={['class.manage', 'student.provision']} />, children: [{ path: 'bao-mat', element: <StaffSecurityPage /> }] },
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
    // FR-CLS-08, D-206: nhập học viên trường liên kết; xếp lớp trong màn cần thêm class.manage.
    {
      element: <RequirePermission any={['student.provision']} />,
      children: [{ path: 'nhap-hoc-vien', element: <ProvisionPage /> }],
    },
  ],
}
