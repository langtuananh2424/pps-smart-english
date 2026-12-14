import orders from '../../assets/icons/star.svg'
import cms from '../../assets/icons/nav-exercises.svg'
import products from '../../assets/icons/nav-courses.svg'
import overview from '../../assets/icons/nav-home.svg'
import links from '../../assets/icons/play.svg'
import staff from '../../assets/icons/nav-profile.svg'
import teaching from '../../assets/icons/nav-teaching.svg'
import ticket from '../../assets/icons/chat.svg'
import students from '../../assets/icons/user.svg'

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
  /** Nhãn ngắn cho tab con (SubNav) */
  tab: string
  desc: string
  perm: string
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
  { to: '/quan-tri/nhan-su', label: 'Nhân sự', perm: 'rbac.manage' },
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
  { label: 'Buổi dạy', icon: teaching, to: '/quan-tri/buoi-day', any: ['report.teaching'] },
  { label: 'CMS', icon: cms, to: '/quan-tri/cms', any: ['cms.content'] },
  { label: 'Nhân sự', icon: staff, to: '/quan-tri/nhan-su', any: STAFF_TABS.map((t) => t.perm), tabs: STAFF_TABS },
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
      { to: '/quan-tri/tong-quan', label: 'Tổng quan', tab: 'Tổng quan', desc: 'Doanh thu, người dùng mới và chi phí AI', perm: 'report.view' },
      { to: '/quan-tri/goi-ban', label: 'Gói bán', tab: 'Gói bán', desc: 'Giá, thời hạn gói khóa học và gói lượt AI', perm: 'product.manage' },
      { to: '/quan-tri/trong-so-ai', label: 'Trọng số lượt AI', tab: 'Trọng số AI', desc: 'Mỗi lần chấm AI trừ bao nhiêu lượt', perm: 'product.manage' },
      { to: '/quan-tri/link-kich-hoat', label: 'Link kích hoạt', tab: 'Link kích hoạt', desc: 'Tặng gói qua link và xem ai đã dùng', perm: 'activation.manage' },
    ],
  },
  {
    id: 'ops',
    label: 'Vận hành',
    icon: orders,
    match: (p) => p.startsWith('/quan-tri/don-hang') || p.startsWith('/quan-tri/ticket') || p.startsWith('/quan-tri/hoc-vien'),
    items: [
      { to: '/quan-tri/don-hang', label: 'Đơn hàng', tab: 'Đơn hàng', desc: 'Theo dõi thanh toán và kích hoạt đơn', perm: 'order.view' },
      { to: '/quan-tri/ticket', label: 'Ticket hỗ trợ', tab: 'Ticket', desc: 'Tiếp nhận và xử lý yêu cầu học viên', perm: 'ticket.manage', match: (p) => p.startsWith('/quan-tri/ticket') && !p.startsWith(SUPPORT_SETTINGS) },
      { to: SUPPORT_SETTINGS, label: 'Cài đặt hỗ trợ', tab: 'Cài đặt hỗ trợ', desc: 'Giờ trực, thời gian phản hồi, Zalo và hotline', perm: 'ticket.manage' },
      { to: '/quan-tri/hoc-vien', label: 'Học viên', tab: 'Học viên', desc: 'Tra cứu hồ sơ và hỗ trợ học viên', perm: 'student.view' },
    ],
  },
  {
    id: 'cms',
    label: 'CMS',
    icon: cms,
    match: (p) => p.startsWith('/quan-tri/cms'),
    items: [
      { to: '/quan-tri/cms', label: 'Tổng quan CMS', tab: 'Tổng quan', desc: 'Lối vào nhanh toàn bộ nội dung học', perm: 'cms.content', match: (p) => p === '/quan-tri/cms' },
      { to: '/quan-tri/cms/khoa-hoc', label: 'Khóa học', tab: 'Khóa học', desc: 'Soạn khóa, cấp độ, chủ đề và bài giảng', perm: 'cms.content' },
      { to: '/quan-tri/cms/ngan-hang', label: 'Ngân hàng câu hỏi', tab: 'Ngân hàng câu hỏi', desc: 'Quản lý câu hỏi và nhập hàng loạt', perm: 'cms.content' },
      { to: '/quan-tri/cms/de-thi', label: 'Đề thi & Quy đổi', tab: 'Đề thi', desc: 'Đề đầu vào, đề khóa và thang Band', perm: 'cms.content' },
      { to: '/quan-tri/cms/luyen-tap', label: 'Luyện tập', tab: 'Luyện tập', desc: 'Đề luyện tập theo kỹ năng, biên soạn riêng', perm: 'cms.content' },
      { to: '/quan-tri/cms/thu-vien-media', label: 'Thư viện media', tab: 'Thư viện media', desc: 'Tải ảnh, audio, video và chép mã M{số}', perm: 'cms.content' },
      { to: '/quan-tri/cms/hoi-dap-goi-y', label: 'Bộ Q&A gợi ý khóa', tab: 'Q&A gợi ý', desc: 'Chữ câu hỏi, lựa chọn và quy đổi trình độ sang band', perm: 'cms.content' },
    ],
  },
  {
    id: 'giao-vu',
    label: 'Giáo vụ',
    icon: products,
    match: (p) => p.startsWith('/giao-vu') || p.startsWith('/quan-tri/buoi-day'),
    items: [
      { to: '/giao-vu', label: 'Chờ xếp lớp', tab: 'Chờ xếp lớp', desc: 'Học viên đã mua chờ xếp vào lớp', perm: 'class.manage', match: (p) => p === '/giao-vu' },
      { to: '/giao-vu/lop', label: 'Lớp học', tab: 'Lớp học', desc: 'Quản lý lớp, sĩ số và thành viên', perm: 'class.manage' },
      { to: '/giao-vu/nhap-hoc-vien', label: 'Nhập học viên', tab: 'Nhập học viên', desc: 'Tạo tài khoản, cấp khóa, xếp lớp từ Excel', perm: 'student.provision' },
      { to: '/giao-vu/lich', label: 'Lịch học', tab: 'Lịch học', desc: 'Theo dõi buổi học và lịch kèm 1-1', perm: 'class.manage' },
      { to: '/giao-vu/giao-vien', label: 'Giáo viên', tab: 'Giáo viên', desc: 'Danh sách và phân công giảng dạy', perm: 'class.manage' },
      { to: '/quan-tri/buoi-day', label: 'Báo cáo buổi dạy', tab: 'Báo cáo', desc: 'Thống kê số buổi đã điểm danh', perm: 'report.teaching' },
      { to: '/giao-vu/cai-dat', label: 'Cài đặt giáo vụ', tab: 'Cài đặt', desc: 'Ngưỡng cảnh báo tụt nhịp và lớp', perm: 'class.manage' },
    ],
  },
  {
    id: 'teaching',
    label: 'Giảng dạy',
    icon: teaching,
    match: (p) => p.startsWith('/giang-day'),
    items: [
      { to: '/giang-day', label: 'Lớp của tôi', tab: 'Lớp của tôi', desc: 'Các lớp đang được phân công dạy', perm: 'class.teach', match: (p) => p === '/giang-day' },
      { to: '/giang-day/lich', label: 'Lịch dạy', tab: 'Lịch dạy', desc: 'Lịch buổi dạy nhóm và kèm 1-1', perm: 'class.teach' },
      { to: '/giang-day/bai-giao', label: 'Bài đã giao', tab: 'Bài đã giao', desc: 'Giao bài tập và chấm bài cho lớp', perm: 'class.teach' },
    ],
  },
  {
    id: 'staff',
    label: 'Nhân sự',
    icon: staff,
    match: (p) =>
      p.startsWith('/quan-tri/vai-tro') ||
      p.startsWith('/quan-tri/nhan-su') ||
      p.startsWith('/quan-tri/tai-khoan') ||
      p.startsWith('/quan-tri/nhat-ky'),
    items: [
      { to: '/quan-tri/vai-tro', label: 'Vai trò & Quyền', tab: 'Vai trò', desc: 'Thiết lập vai trò và quyền hạn', perm: 'rbac.manage' },
      { to: '/quan-tri/nhan-su', label: 'Phân quyền nhân sự', tab: 'Nhân sự', desc: 'Gán vai trò cho từng nhân sự', perm: 'rbac.manage' },
      { to: '/quan-tri/tai-khoan', label: 'Tài khoản', tab: 'Tài khoản', desc: 'Khóa hoặc mở khóa tài khoản', perm: 'user.lock' },
      { to: '/quan-tri/nhat-ky', label: 'Nhật ký thao tác', tab: 'Nhật ký', desc: 'Tra cứu lịch sử thay đổi hệ thống', perm: 'audit.view' },
    ],
  },
]

const CORE_ADMIN_PERMS = ['order.view', 'ticket.manage', 'student.support', 'cms.content', 'rbac.manage', 'user.lock', 'audit.view', 'report.view', 'product.manage', 'activation.manage']
export const ADMIN_PERMS = [...CORE_ADMIN_PERMS, 'student.view', 'report.teaching']

export const hasAdminAccess = (perms?: Set<string>) => !!perms && hasAny(perms, ADMIN_PERMS)

export const staffGroups = (perms: Set<string>): StaffGroup[] =>
  ALL_STAFF_GROUPS.map((g) => ({
    ...g,
    items: g.items.filter((it) => perms.has(it.perm)),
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
