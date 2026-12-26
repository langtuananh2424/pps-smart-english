import orders from '../../assets/icons/star.svg'
import cms from '../../assets/icons/nav-exercises.svg'
import products from '../../assets/icons/nav-courses.svg'
import overview from '../../assets/icons/nav-home.svg'
import links from '../../assets/icons/play.svg'
import teaching from '../../assets/icons/nav-teaching.svg'
import ticket from '../../assets/icons/chat.svg'
import students from '../../assets/icons/user.svg'
import { staffIcon as I } from '../../components/staff/icons'

export interface AdminTab {
  to: string
  label: string
  perm: string
}
export interface AdminItem {
  label: string
  icon: string
  to: string
  any: string[]
  tabs?: AdminTab[]
  soon?: boolean
}

export interface StaffSubItem {
  to: string
  label: string
  desc: string
  perm: string
  /** Quyền khác cũng thấy được mục này. */
  or?: string[]
  /** Icon 18px của mục con (D-211). */
  icon: string
  match?: (path: string) => boolean
}

export interface StaffGroup {
  id: string
  label: string
  icon: string
  items: StaffSubItem[]
  match: (path: string) => boolean
}

export const STAFF_TABS: AdminTab[] = [
  { to: '/quan-tri/vai-tro', label: 'Vai trò', perm: 'rbac.manage' },
  { to: '/quan-tri/tai-khoan', label: 'Tài khoản', perm: 'user.lock' }, // FR-ADM-07
  { to: '/quan-tri/nhat-ky', label: 'Nhật ký', perm: 'audit.view' },
]

// Một chỗ duy nhất khai báo menu và quyền cần có.
export const adminMenu: AdminItem[] = [
  { label: 'Tổng quan', icon: overview, to: '/quan-tri/tong-quan', any: ['report.view'] },
  { label: 'Gói bán', icon: products, to: '/quan-tri/goi-ban', any: ['product.manage'] },
  { label: 'Link kích hoạt', icon: links, to: '/quan-tri/link-kich-hoat', any: ['activation.manage'] },
  { label: 'Đơn hàng', icon: orders, to: '/quan-tri/don-hang', any: ['order.view'] },
  { label: 'Ticket', icon: ticket, to: '/quan-tri/ticket', any: ['ticket.manage'] },
  { label: 'Học viên', icon: students, to: '/quan-tri/hoc-vien', any: ['student.view'] },
  { label: 'Kết quả đầu vào', icon: cms, to: '/quan-tri/dau-vao/ket-qua', any: ['student.view', 'placement.grade'] },
  { label: 'Buổi dạy', icon: teaching, to: '/quan-tri/buoi-day', any: ['report.teaching'] },
  { label: 'CMS', icon: cms, to: '/quan-tri/cms/khoa-hoc', any: ['cms.content', 'cms.manage'] },
  { label: 'Link đầu vào', icon: links, to: '/quan-tri/dau-vao/link', any: ['cms.manage'] },
  { label: 'Ca thi Nói', icon: teaching, to: '/quan-tri/dau-vao/ca-thi', any: ['cms.manage'] },
  { label: 'Chấm đầu vào', icon: cms, to: '/quan-tri/dau-vao/cham', any: ['placement.grade'] },
  { label: 'Thiết lập', icon: I.settings, to: '/quan-tri/tai-khoan', any: STAFF_TABS.map((t) => t.perm), tabs: STAFF_TABS },
]

export const hasAny = (perms: Set<string>, any: string[]) => any.some((p) => perms.has(p))

// Mục có tab thì dẫn vào tab đầu tiên người dùng có quyền.
export const visibleMenu = (perms: Set<string>) =>
  adminMenu.filter((i) => hasAny(perms, i.any)).map((i) => ({ ...i, to: i.tabs?.find((t) => perms.has(t.perm))?.to ?? i.to, prefixes: i.tabs?.map((t) => t.to) ?? [i.to] }))

const SUPPORT_SETTINGS = '/quan-tri/ticket/cai-dat'

const ALL_STAFF_GROUPS: StaffGroup[] = [
  {
    id: 'sales',
    label: 'Kinh doanh',
    icon: overview,
    match: (p) => ['/quan-tri/tong-quan', '/quan-tri/goi-ban', '/quan-tri/trong-so-ai', '/quan-tri/link-kich-hoat'].some((x) => p.startsWith(x)),
    items: [
      { to: '/quan-tri/tong-quan', icon: I.home, label: 'Tổng quan', desc: 'Doanh thu, người dùng mới và chi phí AI', perm: 'report.view' },
      { to: '/quan-tri/goi-ban', icon: I.courses, label: 'Gói bán', desc: 'Giá, thời hạn gói khóa học và gói lượt AI', perm: 'product.manage' },
      { to: '/quan-tri/trong-so-ai', icon: I.ai, label: 'Trọng số lượt AI', desc: 'Mỗi lần chấm AI trừ bao nhiêu lượt', perm: 'product.manage' },
      { to: '/quan-tri/link-kich-hoat', icon: I.link, label: 'Link kích hoạt', desc: 'Tặng gói qua link và xem ai đã dùng', perm: 'activation.manage' },
    ],
  },
  {
    id: 'staff',
    label: 'Thiết lập',
    icon: I.settings,
    match: (p) =>
      p.startsWith('/quan-tri/vai-tro') ||
      p.startsWith('/quan-tri/tai-khoan') ||
      p.startsWith('/quan-tri/nhat-ky'),
    items: [
      { to: '/quan-tri/vai-tro', icon: I.shield, label: 'Vai trò & Quyền', desc: 'Thiết lập vai trò và quyền hạn', perm: 'rbac.manage' },
      { to: '/quan-tri/tai-khoan', icon: I.lock, label: 'Tài khoản', desc: 'Học viên và nhân sự: sửa, phân quyền, đặt lại mật khẩu, khóa', perm: 'user.lock', or: ['rbac.manage'] },
      { to: '/quan-tri/nhat-ky', icon: I.list, label: 'Nhật ký thao tác', desc: 'Tra cứu lịch sử thay đổi hệ thống', perm: 'audit.view' },
    ],
  },
  {
    id: 'cms',
    label: 'CMS',
    icon: cms,
    match: (p) => p.startsWith('/quan-tri/cms'),
    items: [
      { to: '/quan-tri/cms/khoa-hoc', icon: I.courses, label: 'Khóa học', desc: 'Soạn khóa, cấp độ, chủ đề và bài giảng', perm: 'cms.content', or: ['cms.manage'] },
      { to: '/quan-tri/cms/danh-muc-khoa', icon: I.list, label: 'Danh mục khóa', desc: 'Nhóm khóa để học viên lọc: Toàn diện, Theo kỹ năng, Bổ trợ', perm: 'cms.manage' },
      { to: '/quan-tri/cms/ngan-hang', icon: I.exercises, label: 'Ngân hàng câu hỏi', desc: 'Quản lý câu hỏi và nhập hàng loạt', perm: 'cms.content' },
      { to: '/quan-tri/cms/de-thi', icon: I.fileCheck, label: 'Đề thi & Quy đổi', desc: 'Đề đầu vào, đề khóa và thang Band', perm: 'cms.manage' },
      { to: '/quan-tri/cms/luyen-tap', icon: I.quiz, label: 'Luyện tập', desc: 'Đề luyện tập theo kỹ năng, biên soạn riêng', perm: 'cms.content' },
      { to: '/quan-tri/cms/thu-vien-media', icon: I.image, label: 'Thư viện media', desc: 'Tải ảnh, audio, video và chép mã M{số}', perm: 'cms.content' },
      { to: '/quan-tri/cms/hoi-dap-goi-y', icon: I.chat, label: 'Bộ Q&A gợi ý khóa', desc: 'Chữ câu hỏi, lựa chọn và quy đổi trình độ sang band', perm: 'cms.manage' },
    ],
  },
  {
    id: 'giao-vu',
    label: 'Giáo vụ',
    icon: products,
    match: (p) => p.startsWith('/giao-vu') || p.startsWith('/quan-tri/buoi-day'),
    items: [
      { to: '/giao-vu', icon: I.clock, label: 'Chờ xếp lớp', desc: 'Học viên đã mua chờ xếp vào lớp', perm: 'class.manage', match: (p) => p === '/giao-vu' },
      { to: '/giao-vu/lop', icon: I.users, label: 'Lớp học', desc: 'Quản lý lớp, sĩ số và thành viên', perm: 'class.manage' },
      { to: '/giao-vu/nhap-hoc-vien', icon: I.upload, label: 'Nhập học viên', desc: 'Tạo tài khoản, cấp khóa, xếp lớp từ Excel', perm: 'student.provision' },
      { to: '/giao-vu/lich', icon: I.calendar, label: 'Lịch học', desc: 'Theo dõi buổi học và lịch kèm 1-1', perm: 'class.manage' },
      { to: '/giao-vu/giao-vien', icon: I.teaching, label: 'Giáo viên', desc: 'Người dạy và lịch dạy', perm: 'class.manage' },
      { to: '/quan-tri/buoi-day', icon: I.chart, label: 'Báo cáo buổi dạy', desc: 'Thống kê số buổi đã điểm danh', perm: 'report.teaching' },
      { to: '/giao-vu/cai-dat', icon: I.settings, label: 'Cài đặt giáo vụ', desc: 'Ngưỡng cảnh báo tụt nhịp và lớp', perm: 'class.manage' },
    ],
  },
  {
    id: 'teaching',
    label: 'Giảng dạy',
    icon: teaching,
    match: (p) => p.startsWith('/giang-day'),
    items: [
      { to: '/giang-day', icon: I.users, label: 'Lớp của tôi', desc: 'Các lớp đang được phân công dạy', perm: 'class.teach', match: (p) => p === '/giang-day' },
      { to: '/giang-day/lich', icon: I.calendar, label: 'Lịch dạy', desc: 'Lịch buổi dạy nhóm và kèm 1-1', perm: 'class.teach' },
      { to: '/giang-day/bai-giao', icon: I.edit, label: 'Bài đã giao', desc: 'Giao bài tập và chấm bài cho lớp', perm: 'class.teach' },
    ],
  },
  {
    id: 'ops',
    label: 'Vận hành',
    icon: orders,
    match: (p) => p.startsWith('/quan-tri/don-hang') || p.startsWith('/quan-tri/ticket') || p.startsWith('/quan-tri/hoc-vien') || p.startsWith('/quan-tri/dau-vao'),
    items: [
      { to: '/quan-tri/don-hang', icon: I.receipt, label: 'Đơn hàng', desc: 'Theo dõi thanh toán và kích hoạt đơn', perm: 'order.view' },
      { to: '/quan-tri/ticket', icon: I.chat, label: 'Ticket hỗ trợ', desc: 'Tiếp nhận và xử lý yêu cầu học viên', perm: 'ticket.manage', match: (p) => p.startsWith('/quan-tri/ticket') && !p.startsWith(SUPPORT_SETTINGS) },
      { to: SUPPORT_SETTINGS, icon: I.settings, label: 'Cài đặt hỗ trợ', desc: 'Giờ trực, thời gian phản hồi, Zalo và hotline', perm: 'ticket.manage' },
      { to: '/quan-tri/hoc-vien', icon: I.user, label: 'Học viên', desc: 'Tra cứu hồ sơ và hỗ trợ học viên', perm: 'student.view' },
      { to: '/quan-tri/dau-vao/link', icon: I.link, label: 'Link đầu vào', desc: 'Link làm bài đủ kỹ năng', perm: 'cms.manage' },
      { to: '/quan-tri/dau-vao/ca-thi', icon: I.calendar, label: 'Ca thi Nói', desc: 'Ca thi Nói đầu vào', perm: 'cms.manage' },
      { to: '/quan-tri/dau-vao/cham', icon: I.edit, label: 'Chấm đầu vào', desc: 'Chấm bài Viết đầu vào', perm: 'placement.grade' },
      { to: '/quan-tri/dau-vao/ket-qua', icon: I.fileCheck, label: 'Kết quả đầu vào', desc: 'Người làm kiểm tra đầu vào và điểm', perm: 'student.view', or: ['placement.grade'] },
    ],
  },
]

const CORE_ADMIN_PERMS = ['order.view', 'ticket.manage', 'student.support', 'cms.manage', 'rbac.manage', 'user.lock', 'audit.view', 'report.view', 'product.manage', 'activation.manage']
export const ADMIN_PERMS = [...CORE_ADMIN_PERMS, 'cms.content', 'student.view', 'report.teaching', 'placement.grade']

export const hasAdminAccess = (perms?: Set<string>) => !!perms && hasAny(perms, ADMIN_PERMS)

export const staffGroups = (perms: Set<string>): StaffGroup[] =>
  ALL_STAFF_GROUPS.map((g) => ({
    ...g,
    items: g.items.filter((it) => hasAny(perms, [it.perm, ...(it.or ?? [])])),
  })).filter((g) => g.items.length > 0)

export const hasStaffAccess = (perms?: Set<string>) => !!perms && staffGroups(perms).length > 0

export function staffSwapLabel(perms?: Set<string>): string {
  if (!perms) return 'Quản trị'
  if (hasAny(perms, CORE_ADMIN_PERMS)) return 'Quản trị'
  if (perms.has('class.manage')) return 'Giáo vụ'
  if (perms.has('class.teach')) return 'Giảng dạy'
  return 'Quản trị'
}

export function staffHomePath(perms?: Set<string>): string {
  if (!perms) return '/'
  if (hasAny(perms, CORE_ADMIN_PERMS)) return '/quan-tri'
  if (perms.has('class.manage')) return '/giao-vu'
  if (perms.has('class.teach')) return '/giang-day'
  if (hasAny(perms, ADMIN_PERMS)) return '/quan-tri'
  return '/'
}

export function canVisitNext(path: string, perms?: Set<string>, canAccessStudentPortal = true): boolean {
  if (!perms) return path === '/' || !path.startsWith('/quan-tri')
  if (path.startsWith('/quan-tri')) return hasAdminAccess(perms)
  if (path.startsWith('/giao-vu')) return perms.has('class.manage')
  if (path.startsWith('/giang-day')) return perms.has('class.teach') || perms.has('class.manage')
  return canAccessStudentPortal
}
