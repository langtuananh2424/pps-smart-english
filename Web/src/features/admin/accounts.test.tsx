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

  test('thiếu quyền user.lock thì bị chặn và không gọi API', async () => {
    const calls = mockApi(perms(['rbac.manage']))
    renderAt('/quan-tri/tai-khoan')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    expect(calls.some((c) => c.startsWith('/api/admin/accounts'))).toBe(false)
  })
})
