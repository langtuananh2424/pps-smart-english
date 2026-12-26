import { Link } from 'react-router'
import { NETWORK_ERROR } from '../../../auth/formErrors'
import { ApiError } from '../../../lib/api'
import { buttonClass, labelClass, Status as StatusDot } from '../../../components/staff'
import type { Status } from './api'

export const CMS = '/quan-tri/cms'
export const COURSES = `${CMS}/khoa-hoc`
export const courseUrl = (id: number | string) => `${CMS}/khoa-hoc/${id}`

export const StatusPill = ({ status }: { status: Status }) =>
  status === 'PUBLISHED' ? <StatusDot tone="success">Xuất bản</StatusDot> : <StatusDot>Nháp</StatusDot>

export const Crumb = ({ to, children }: { to: string; children: string }) => (
  <Link to={to} className="inline-flex min-h-11 items-center self-start font-extrabold text-brand-strong underline">
    {children}
  </Link>
)

// 401/403 báo không có quyền; còn lại lấy thông điệp máy chủ (400/409) hoặc lỗi mạng.
export const NO_PERMISSION = 'Bạn không có quyền thực hiện thao tác này.'
export const writeMessage = (e: unknown) => (e instanceof ApiError ? (e.status === 401 || e.status === 403 ? NO_PERMISSION : e.message) : NETWORK_ERROR)

// Giữ tên cũ cho các trang CMS khác; kiểu nút lấy từ bộ thành phần khu vận hành.
export const pillPrimary = buttonClass('primary')
export const pillOutline = buttonClass('secondary')

export const staffLabelCls = labelClass
