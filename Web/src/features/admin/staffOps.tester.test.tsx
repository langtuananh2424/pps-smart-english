import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// #122 (D-194): tab con đầu panel và bảng quyền mới không được lộ mục thiếu quyền hay đổi dữ liệu gửi đi.
const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }) })
const tabs = async (label: string) => within(await screen.findByRole('navigation', { name: label })).getAllByRole('link')

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('StaffSubNav theo quyền', () => {
  test('giáo vụ không có report.teaching: không có tab Báo cáo, tab đang mở đánh dấu', async () => {
    mockApi({ ...base(['class.manage']), '/api/admin/classes/courses': () => json(200, []) })
    renderAt('/giao-vu/cai-dat')
    const links = await tabs('Giáo vụ')
    expect(links.map((a) => a.textContent)).toEqual(['Chờ xếp lớp', 'Lớp học', 'Lịch học', 'Giáo viên', 'Cài đặt'])
    expect(links.find((a) => a.getAttribute('aria-current') === 'page')?.textContent).toBe('Cài đặt')
  })

  test('giáo vụ có thêm report.teaching: có tab Báo cáo trỏ /quan-tri/buoi-day; tab gốc /giao-vu không sáng ở trang con', async () => {
    mockApi({ ...base(['class.manage', 'report.teaching']), '/api/admin/classes/courses': () => json(200, []) })
    renderAt('/giao-vu/cai-dat')
    const links = await tabs('Giáo vụ')
    expect(links.find((a) => a.textContent === 'Báo cáo')).toHaveAttribute('href', '/quan-tri/buoi-day')
    expect(links.find((a) => a.textContent === 'Chờ xếp lớp')).not.toHaveAttribute('aria-current')
  })

  test('chỉ có report.teaching: nhóm Giáo vụ còn một mục nên không có tab con', async () => {
    mockApi({ ...base(['report.teaching']), '/api/admin/reports/teaching/classes': () => json(200, []) })
    renderAt('/quan-tri/buoi-day')
    await screen.findByRole('heading', { name: 'Báo cáo số buổi dạy' })
    expect(screen.queryByRole('navigation', { name: 'Giáo vụ' })).not.toBeInTheDocument()
  })

  test('nhân sự chỉ có rbac.manage: tab Vai trò, Nhân sự; không lộ Tài khoản, Nhật ký', async () => {
    mockApi({ ...base(['rbac.manage']), '/api/admin/roles': () => json(200, []) })
    renderAt('/quan-tri/vai-tro')
    const links = await tabs('Nhân sự')
    expect(links.map((a) => a.textContent)).toEqual(['Vai trò', 'Nhân sự'])
    expect(links.map((a) => a.getAttribute('href'))).toEqual(['/quan-tri/vai-tro', '/quan-tri/nhan-su'])
  })

  test('trang 403 trong nhóm vẫn chỉ hiện tab có quyền', async () => {
    mockApi({ ...base(['audit.view', 'user.lock']), '/api/admin/audit-logs?limit=50': () => json(200, { data: [], nextCursor: null }) })
    renderAt('/quan-tri/vai-tro')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    const links = await tabs('Nhân sự')
    expect(links.map((a) => a.textContent)).toEqual(['Tài khoản', 'Nhật ký'])
  })
})

describe('PermissionMatrix: checkbox nhóm', () => {
  const catalog = [
    { code: 'cms.content', module: 'CMS', description: 'Soạn nội dung khóa học' },
    { code: 'report.view', module: 'CMS', description: 'Xem dashboard' },
    { code: 'order.view', module: 'Đơn hàng', description: 'Xem đơn' },
  ]
  const editor = { id: 2, code: 'EDITOR', name: 'Biên tập viên', permissions: ['cms.content'], memberCount: 3 }

  test('nhóm bật một phần là indeterminate; bấm nhóm bật đủ, bấm lần nữa tắt hết; chỉ gửi quyền của nhóm đó', async () => {
    const bodies: unknown[] = []
    mockApi({
      ...base(['rbac.manage']),
      '/api/admin/roles': () => json(200, [editor]),
      '/api/admin/permissions': () => json(200, catalog),
      '/api/admin/roles/2/permissions': (b) => {
        bodies.push(b)
        return json(200, { ...editor, permissions: (b as { permissions: string[] }).permissions })
      },
    })
    renderAt('/quan-tri/vai-tro/2')
    const user = userEvent.setup()
    const group = (await screen.findByRole('checkbox', { name: 'Nhóm CMS' })) as HTMLInputElement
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
    await user.click(screen.getByRole('button', { name: 'Lưu vai trò' }))
    await waitFor(() => expect(bodies).toHaveLength(1))
    expect([...(bodies[0] as { permissions: string[] }).permissions].sort()).toEqual(['cms.content', 'report.view'])

    await user.click(screen.getByRole('checkbox', { name: 'Nhóm CMS' }))
    expect(screen.getByRole('checkbox', { name: 'cms.content' })).not.toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'report.view' })).not.toBeChecked()
  })
})
