import { Navigate, type RouteObject } from 'react-router'
import { AccountConfirmPage } from './AccountConfirmPage'
import { AccountsPage } from './AccountsPage'
import { ActivationLinkDetailPage } from './ActivationLinkDetailPage'
import { ActivationLinksPage } from './ActivationLinksPage'
import { AdminIndex, AdminShell } from './AdminShell'
import { AiWeightsPage } from './AiWeightsPage'
import { AuditPage } from './AuditPage'
import { DashboardPage } from './DashboardPage'
import { OrderDetailPage } from './OrderDetailPage'
import { OrdersPage } from './OrdersPage'
import { PlacementGradingDetailPage } from './placement/GradingDetailPage'
import { PlacementGradingPage } from './placement/GradingPage'
import { PlacementSessionDetailPage } from './placement/SessionDetailPage'
import { PlacementSessionsPage } from './placement/SessionsPage'
import { PlacementResultDetailPage } from './placement/PlacementResultDetailPage'
import { PlacementResultsPage } from './placement/PlacementResultsPage'
import { ProductsPage } from './ProductsPage'
import { bankEditorRoute, bankListRoute } from './cms/questions/routes'
import { examRoutes } from './cms/exams/routes'
import { importRoutes } from './cms/import/routes'
import { cmsContentRoutes, cmsManageRoutes, cmsSharedRoutes } from './cms/routes'
import { RequirePermission } from './guards'
import { ADMIN_PERMS, STAFF_TABS } from './menu'
import { StaffSecurityPage } from '../security/StaffSecurityPage'
import { RolesPage } from './RolesPage'
import { StudentProfilePage } from './StudentProfilePage'
import { StudentsPage } from './StudentsPage'
import { TicketDetailPage } from './support/TicketDetailPage'
import { SupportSettingsPage } from './support/SupportSettingsPage'
import { TicketInboxPage } from './support/TicketInboxPage'
import { TeachingReportPage } from './TeachingReportPage'

const guarded = (perm: string, children: RouteObject[]): RouteObject => ({ element: <RequirePermission any={[perm]} />, children })

// FR-ADM-04/05: khung quản trị; mỗi route kiểm quyền độc lập nên gõ thẳng URL cũng bị chặn.
export const adminRoutes: RouteObject = {
  path: '/quan-tri',
  element: <AdminShell />,
  children: [
    { index: true, element: <AdminIndex /> },
    // FR-AUTH-02: ai vào được khu quản trị đều tự đổi mật khẩu được.
    { element: <RequirePermission any={ADMIN_PERMS} />, children: [{ path: 'bao-mat', element: <StaffSecurityPage /> }] },
    // FR-ADM-03, FR-COM-07, FR-COM-04: khu Kinh doanh.
    guarded('report.view', [{ path: 'tong-quan', element: <DashboardPage /> }]),
    guarded('product.manage', [
      { path: 'goi-ban', element: <ProductsPage /> },
      { path: 'trong-so-ai', element: <AiWeightsPage /> }, // D-32
    ]),
    guarded('activation.manage', [
      { path: 'link-kich-hoat', element: <ActivationLinksPage /> },
      { path: 'link-kich-hoat/:id', element: <ActivationLinkDetailPage /> },
    ]),
    guarded('order.view', [
      { path: 'don-hang', element: <OrdersPage /> },
      { path: 'don-hang/:id', element: <OrderDetailPage /> },
    ]),
    guarded('student.view', [
      { path: 'hoc-vien', element: <StudentsPage /> },
      { path: 'hoc-vien/:id', element: <StudentProfilePage /> },
    ]),
    // Kết quả đầu vào (FR-ADM-06, D-262).
    {
      element: <RequirePermission any={['student.view', 'placement.grade']} />,
      children: [
        { path: 'dau-vao/ket-qua', element: <PlacementResultsPage /> },
        { path: 'dau-vao/ket-qua/:id', element: <PlacementResultDetailPage /> },
      ],
    },
    guarded('cms.manage', [
      { path: 'dau-vao/ca-thi', element: <PlacementSessionsPage /> },
      { path: 'dau-vao/ca-thi/:id', element: <PlacementSessionDetailPage /> },
      { path: 'dau-vao/link/*', element: <Navigate to="/quan-tri/dau-vao/ca-thi" replace /> }, // D-263: gộp vào Ca thi
    ]),
    guarded('placement.grade', [
      { path: 'dau-vao/cham', element: <PlacementGradingPage /> },
      { path: 'dau-vao/cham/:id', element: <PlacementGradingDetailPage /> },
    ]),
    // Hộp thư ticket (#30, FR-SUP-02).
    guarded('ticket.manage', [
      { path: 'ticket', element: <TicketInboxPage /> },
      { path: 'ticket/:id', element: <TicketDetailPage /> },
    ]),
    // Cài đặt hỗ trợ (D-128): xem với ticket.manage hoặc support.configure, trang tự khóa ô khi không có quyền sửa.
    { element: <RequirePermission any={['ticket.manage', 'support.configure']} />, children: [{ path: 'ticket/cai-dat', element: <SupportSettingsPage /> }] },
    // Báo cáo số buổi dạy (#62, D-176).
    guarded('report.teaching', [{ path: 'buoi-day', element: <TeachingReportPage /> }]),
    // Bỏ trang Tổng quan CMS: sidebar đã liệt kê mọi trang CMS; link cũ /quan-tri/cms chuyển sang Khóa học.
    {
      element: <RequirePermission any={['cms.content', 'cms.manage']} />,
      children: [
        { path: 'cms', element: <Navigate to="/quan-tri/cms/khoa-hoc" replace /> },
        ...cmsSharedRoutes,
        { path: 'cms', children: [bankEditorRoute, ...importRoutes] },
      ],
    },
    guarded('cms.content', [...cmsContentRoutes, { path: 'cms', children: [bankListRoute] }]),
    guarded('cms.manage', [...cmsManageRoutes, { path: 'cms', children: examRoutes }]),
    {
      element: <RequirePermission any={STAFF_TABS.map((t) => t.perm)} />,
      children: [
        guarded('rbac.manage', [
          { path: 'vai-tro', element: <RolesPage /> },
          { path: 'vai-tro/:id', element: <Navigate to="/quan-tri/vai-tro" replace /> }, // link cũ: tạo, sửa giờ là hộp thoại
          { path: 'nhan-su', element: <Navigate to="/quan-tri/tai-khoan?kind=STAFF" replace /> }, // D-235: gộp vào màn Tài khoản
          { path: 'nhan-su/:id', element: <Navigate to="/quan-tri/tai-khoan?kind=STAFF" replace /> },
        ]),
        { element: <RequirePermission any={['user.lock', 'rbac.manage']} />, children: [{ path: 'tai-khoan', element: <AccountsPage /> }] },
        guarded('user.lock', [
          { path: 'tai-khoan/:id/khoa', element: <AccountConfirmPage mode="lock" /> },
          { path: 'tai-khoan/:id/mo-khoa', element: <AccountConfirmPage mode="unlock" /> },
        ]),
        guarded('audit.view', [{ path: 'nhat-ky', element: <AuditPage /> }]),
      ],
    },
  ],
}
