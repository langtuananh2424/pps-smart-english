import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const perms = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }), '/api/admin/roles': () => json(200, []) })
const row = (id: number, name: string, status: 'ACTIVE' | 'LOCKED' | 'DELETED') => ({ id, email: `${name}@x.vn`, displayName: name, roles: ['STUDENT'], status, createdAt: '2026-01-01T00:00:00Z' })
const LIST = '/api/admin/accounts?limit=20&page=1'

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('quản lý tài khoản (FR-ADM-07)', () => {
  test('danh sách ẩn nút khóa với chính mình và lọc theo trạng thái gửi đúng query', async () => {
    const calls = mockApi({
      ...perms(['user.lock']),
      [LIST]: () => json(200, { data: [row(1, 'Lan', 'ACTIVE'), row(2, 'Minh', 'ACTIVE'), row(3, 'Hoa', 'LOCKED')], nextCursor: null }),
      '/api/admin/accounts?status=LOCKED&limit=20&page=1': () => json(200, { data: [row(3, 'Hoa', 'LOCKED')], nextCursor: null }),
    })
    renderAt('/quan-tri/tai-khoan')
    expect(await screen.findByRole('link', { name: 'Khóa Minh' })).toHaveAttribute('href', '/quan-tri/tai-khoan/2/khoa')
    expect(screen.queryByRole('link', { name: /Khóa Lan/ })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Mở khóa Hoa' })).toHaveAttribute('href', '/quan-tri/tai-khoan/3/mo-khoa')
    await userEvent.selectOptions(screen.getByLabelText('Trạng thái'), 'LOCKED')
    await waitFor(() => expect(calls).toContain('/api/admin/accounts?status=LOCKED&limit=20&page=1'))
    await waitFor(() => expect(screen.queryByRole('link', { name: 'Khóa Minh' })).not.toBeInTheDocument())
  })

  test('tài khoản học viên đã tự xóa chỉ hiện nhãn Đã xóa, không có nút khóa hay mở khóa', async () => {
    const calls = mockApi({
      ...perms(['user.lock']),
      [LIST]: () => json(200, { data: [row(4, 'Tuan', 'DELETED'), row(2, 'Minh', 'ACTIVE')], nextCursor: null }),
      '/api/admin/accounts?status=DELETED&limit=20&page=1': () => json(200, { data: [row(4, 'Tuan', 'DELETED')], nextCursor: null }),
    })
    renderAt('/quan-tri/tai-khoan')
    expect(await screen.findByRole('link', { name: 'Khóa Minh' })).toBeInTheDocument()
    expect(screen.getAllByText('Đã xóa').length).toBeGreaterThan(0)
    expect(screen.queryByRole('link', { name: /Tuan/ })).not.toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('Trạng thái'), 'DELETED')
    await waitFor(() => expect(calls).toContain('/api/admin/accounts?status=DELETED&limit=20&page=1'))
  })

  test('khóa bắt buộc lý do rồi gửi body {reason} và quay về danh sách', async () => {
    let body: unknown
    let posts = 0
    mockApi({
      ...perms(['user.lock']),
      [LIST]: () => json(200, { data: [row(2, 'Minh', 'ACTIVE')], nextCursor: null }),
      '/api/admin/users/2/lock': (b) => {
        posts++
        body = b
        return json(200, row(2, 'Minh', 'LOCKED'))
      },
    })
    const router = renderAt('/quan-tri/tai-khoan')
    await userEvent.click(await screen.findByRole('link', { name: 'Khóa Minh' }))
    expect(await screen.findByText('Sẽ ghi nhật ký')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Khóa tài khoản' }))
    expect(await screen.findByText('Vui lòng nhập lý do thay đổi')).toBeInTheDocument()
    expect(posts).toBe(0)
    await userEvent.type(screen.getByLabelText('Lý do · Bắt buộc'), 'Vi phạm')
    await userEvent.click(screen.getByRole('button', { name: 'Khóa tài khoản' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/quan-tri/tai-khoan'))
    expect(body).toEqual({ reason: 'Vi phạm' })
  })

  test('lỗi last_admin hiện thông điệp rõ và ở lại trang xác nhận', async () => {
    mockApi({
      ...perms(['user.lock']),
      [LIST]: () => json(200, { data: [row(2, 'Minh', 'ACTIVE')], nextCursor: null }),
      '/api/admin/users/2/lock': () => json(409, { error: { code: 'last_admin', message: 'x' } }),
    })
    const router = renderAt('/quan-tri/tai-khoan')
    await userEvent.click(await screen.findByRole('link', { name: 'Khóa Minh' }))
    await userEvent.type(await screen.findByLabelText('Lý do · Bắt buộc'), 'Vi phạm')
    await userEvent.click(screen.getByRole('button', { name: 'Khóa tài khoản' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Không thể khóa quản trị viên cuối cùng còn hoạt động.')
    expect(router.state.location.pathname).toBe('/quan-tri/tai-khoan/2/khoa')
  })

  test('mở khóa không có ô lý do, gửi body rỗng', async () => {
    let body: unknown = 'chưa gọi'
    mockApi({
      ...perms(['user.lock']),
      [LIST]: () => json(200, { data: [row(3, 'Hoa', 'LOCKED')], nextCursor: null }),
      '/api/admin/users/3/unlock': (b) => {
        body = b
        return json(200, row(3, 'Hoa', 'ACTIVE'))
      },
    })
    const router = renderAt('/quan-tri/tai-khoan')
    await userEvent.click(await screen.findByRole('link', { name: 'Mở khóa Hoa' }))
    expect(screen.queryByLabelText('Lý do · Bắt buộc')).not.toBeInTheDocument()
    await userEvent.click(await screen.findByRole('button', { name: 'Mở khóa' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/quan-tri/tai-khoan'))
    expect(body).toEqual({})
  })

  test('thiếu cả hai quyền thì bị chặn và không gọi API', async () => {
    const calls = mockApi(perms(['audit.view']))
    renderAt('/quan-tri/tai-khoan')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    expect(calls.some((c) => c.startsWith('/api/admin/accounts'))).toBe(false)
  })

  test('chỉ có rbac.manage: chỉ xem nhân sự, có Phân quyền, không có Sửa hay Khóa', async () => {
    const calls = mockApi({ ...perms(['rbac.manage']), '/api/admin/users?limit=20&page=1': () => json(200, { data: [{ ...row(2, 'Minh', 'ACTIVE'), roles: ['TEACHER'] }], nextCursor: null }) })
    renderAt('/quan-tri/tai-khoan')
    expect(await screen.findByRole('button', { name: 'Phân quyền Minh' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Sửa Minh' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Khóa Minh' })).not.toBeInTheDocument()
    expect(screen.queryByRole('group', { name: 'Loại tài khoản' })).not.toBeInTheDocument()
    expect(calls.some((c) => c.startsWith('/api/admin/accounts'))).toBe(false)
  })

  test('tab Nhân sự, Học viên lọc theo loại; Phân quyền chỉ có ở nhân sự; link cũ mở tab Nhân sự', async () => {
    const teacher = { ...row(2, 'Minh', 'ACTIVE'), roles: ['TEACHER'] }
    const calls = mockApi({
      ...perms(['user.lock', 'rbac.manage']),
      '/api/admin/accounts?kind=STAFF&limit=20&page=1': () => json(200, { data: [teacher], nextCursor: null }),
      '/api/admin/accounts?kind=STUDENT&limit=20&page=1': () => json(200, { data: [row(3, 'Hoa', 'ACTIVE')], nextCursor: null }),
    })
    const router = renderAt('/quan-tri/nhan-su')
    expect(await screen.findByRole('button', { name: 'Phân quyền Minh' })).toBeInTheDocument()
    expect(router.state.location.pathname + router.state.location.search).toBe('/quan-tri/tai-khoan?kind=STAFF')
    expect(screen.getByRole('button', { name: 'Nhân sự', pressed: true })).toBeInTheDocument()
    for (const n of ['Sửa Minh', 'Đặt lại mật khẩu Minh']) expect(screen.getByRole('button', { name: n })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Khóa Minh' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Học viên' }))
    expect(await screen.findByRole('button', { name: 'Sửa Hoa' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Phân quyền Hoa' })).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Vai trò')).not.toBeInTheDocument()
    expect(calls).toContain('/api/admin/accounts?kind=STUDENT&limit=20&page=1')
  })

  test('chỉ có user.lock: nhân sự chỉ khóa được, không sửa, không đặt lại mật khẩu', async () => {
    mockApi({ ...perms(['user.lock']), [LIST]: () => json(200, { data: [{ ...row(2, 'Minh', 'ACTIVE'), roles: ['TEACHER'] }], nextCursor: null }) })
    renderAt('/quan-tri/tai-khoan')
    expect(await screen.findByRole('link', { name: 'Khóa Minh' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Minh|Tạo nhân sự/ })).not.toBeInTheDocument()
  })
})
