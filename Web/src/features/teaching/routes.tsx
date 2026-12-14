import type { RouteObject } from 'react-router'
import { RequirePermission } from '../admin/guards'
import { StaffSecurityPage } from '../security/StaffSecurityPage'
import { AssignPage } from './AssignPage'
import { AttendancePage } from './AttendancePage'
import { AllAssignmentsPage, ClassAssignmentsPage } from './AssignmentsPage'
import { ClassesPage } from './ClassesPage'
import { GradePage } from './GradePage'
import { ProgressPage } from './ProgressPage'
import { SchedulePage } from './SchedulePage'
import { SessionFormPage } from './SessionFormPage'
import { StudentProfilePage } from './StudentProfilePage'
import { SubmissionsPage } from './SubmissionsPage'
import { TeachingShell } from './TeachingShell'
import { UnlockPage } from './UnlockPage'

// #61, #62: khu giảng dạy. Kiểm tra quyền class.teach/class.manage trên route và chi tiết theo lớp ở API (NFR-SEC-05).
export const teachingRoutes: RouteObject = {
  path: '/giang-day',
  element: <TeachingShell />,
  children: [
    {
      element: <RequirePermission any={['class.teach', 'class.manage']} />,
      children: [
        { path: 'bao-mat', element: <StaffSecurityPage /> },
        { index: true, element: <ClassesPage /> },
        { path: 'lich', element: <SchedulePage /> },
        { path: 'lich/tao', element: <SessionFormPage /> },
        { path: 'lich/:classId/:sessionId/sua', element: <SessionFormPage /> },
        { path: 'lich/:classId/:sessionId/diem-danh', element: <AttendancePage /> },
        { path: 'bai-giao', element: <AllAssignmentsPage /> },
        { path: 'lop/:classId', element: <ProgressPage /> },
        { path: 'lop/:classId/hoc-vien/:userId', element: <StudentProfilePage /> },
        { path: 'lop/:classId/mo-unit', element: <UnlockPage /> },
        { path: 'lop/:classId/giao-bai', element: <AssignPage /> },
        { path: 'lop/:classId/bai-giao', element: <ClassAssignmentsPage /> },
        { path: 'lop/:classId/bai-giao/:assignmentId', element: <SubmissionsPage /> },
        { path: 'lop/:classId/bai-giao/:assignmentId/bai-nop/:attemptId', element: <GradePage /> },
      ],
    },
  ],
}
