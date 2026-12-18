import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// #122 (D-194): tab con đầu panel và bảng quyền mới không được lộ mục thiếu quyền hay đổi dữ liệu gửi đi.
const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }) })
const tabs = async (label: string) => within(await screen.findByRole('navigation', { name: label })).findAllByRole('link')
const GV = 'Điều hướng giáo vụ'
const QT = 'Điều hướng quản trị'

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('sidebar nhân sự theo quyền', () => {
  test('giáo vụ không có report.teaching: không có mục Báo cáo, mục đang mở đánh dấu', async () => {
    mockApi({ ...base(['class.manage']), '/api/admin/classes/courses': () => json(200, []) })
    renderAt('/giao-vu/cai-dat')
    const links = await tabs(GV)
    expect(links.map((a) => a.textContent)).toEqual(['Chờ xếp lớp', 'Lớp học', 'Lịch học', 'Giáo viên', 'Cài đặt giáo vụ'])
    expect(links.find((a) => a.getAttribute('aria-current') === 'page')?.textContent).toBe('Cài đặt giáo vụ')
  })

  test('giáo vụ có thêm report.teaching: có mục Báo cáo buổi dạy trỏ /quan-tri/buoi-day; mục gốc /giao-vu không sáng ở trang con', async () => {
    mockApi({ ...base(['class.manage', 'report.teaching']), '/api/admin/classes/courses': () => json(200, []) })
    renderAt('/giao-vu/cai-dat')
    const links = await tabs(GV)
    expect(links.find((a) => a.textContent === 'Báo cáo buổi dạy')).toHaveAttribute('href', '/quan-tri/buoi-day')
    expect(links.find((a) => a.textContent === 'Chờ xếp lớp')).not.toHaveAttribute('aria-current')
  })

  test('chỉ có report.teaching: nhóm Giáo vụ chỉ còn một mục', async () => {
    mockApi({ ...base(['report.teaching']), '/api/admin/reports/teaching/classes': () => json(200, []) })
    renderAt('/quan-tri/buoi-day')
    await screen.findByRole('heading', { name: 'Báo cáo số buổi dạy' })
    expect((await tabs(QT)).map((a) => a.textContent)).toEqual(['Báo cáo buổi dạy'])
  })

  test('nhân sự chỉ có rbac.manage: Vai trò, Tài khoản; không lộ Nhật ký', async () => {
    mockApi({ ...base(['rbac.manage']), '/api/admin/roles': () => json(200, []) })
    renderAt('/quan-tri/vai-tro')
    const links = await tabs(QT)
    expect(links.map((a) => a.textContent)).toEqual(['Vai trò & Quyền', 'Tài khoản'])
    expect(links.map((a) => a.getAttribute('href'))).toEqual(['/quan-tri/vai-tro', '/quan-tri/tai-khoan'])
  })

  test('trang 403 trong nhóm vẫn chỉ hiện mục có quyền', async () => {
    mockApi({ ...base(['audit.view', 'user.lock']), '/api/admin/audit-logs?limit=50': () => json(200, { data: [], nextCursor: null }) })
    renderAt('/quan-tri/vai-tro')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    const links = await tabs(QT)
    expect(links.map((a) => a.textContent)).toEqual(['Tài khoản', 'Nhật ký thao tác'])
  })
})

describe('PermissionMatrix: checkbox nhóm', () => {
  const catalog = [
    { code: 'cms.content', module: 'cms', description: 'Soạn nội dung khóa học' },
    { code: 'report.view', module: 'cms', description: 'Xem dashboard' },
    { code: 'order.view', module: 'Đơn hàng', description: 'Xem đơn' },
  ]
  const editor = { id: 2, code: 'EDITOR', name: 'Biên tập viên', permissions: ['cms.content'], memberCount: 3 }

  test('nhóm bật một phần là indeterminate; bấm nhóm bật đủ, bấm lần nữa tắt hết; chỉ gửi quyền của nhóm đó', async () => {
    const bodies: unknown[] = []
    mockApi({
      ...base(['rbac.manage']),
      '/api/admin/roles': () => json(200, [editor]),
      '/api/admin/permissions': () => json(200, catalog),
      '/api/admin/roles/2': (b) => {
        bodies.push(b)
        return json(200, { ...editor, permissions: (b as { permissions: string[] }).permissions })
      },
    })
    renderAt('/quan-tri/vai-tro')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Sửa tên và quyền Biên tập viên' }))
    const group = (await screen.findByRole('checkbox', { name: 'Nhóm Nội dung khóa học' })) as HTMLInputElement
    expect(group.indeterminate).toBe(true)
    expect(group).not.toBeChecked()
    expect((screen.getByRole('checkbox', { name: 'Nhóm Đơn hàng' }) as HTMLInputElement).indeterminate).toBe(false)

    await user.click(group)
    expect(screen.getByRole('checkbox', { name: 'cms.content' })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'report.view' })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'order.view' })).not.toBeChecked()
    expect(group).toBeChecked()
    expect(group.indeterminate).toBe(false)

    await user.type(screen.getByLabelText('Lý do · Bắt buộc'), 'Bật cả nhóm')
    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
    await waitFor(() => expect(bodies).toHaveLength(1))
    expect([...(bodies[0] as { permissions: string[] }).permissions].sort()).toEqual(['cms.content', 'report.view'])

    await user.click(await screen.findByRole('button', { name: 'Sửa tên và quyền Biên tập viên' }))
    await user.click(await screen.findByRole('checkbox', { name: 'Nhóm Nội dung khóa học' })) // đủ nhóm
    await user.click(screen.getByRole('checkbox', { name: 'Nhóm Nội dung khóa học' }))
    expect(screen.getByRole('checkbox', { name: 'cms.content' })).not.toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'report.view' })).not.toBeChecked()
  })
})
