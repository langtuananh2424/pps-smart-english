import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const minh = { id: 2, username: 'minh', email: 'minh@x.vn', displayName: 'Minh', roles: ['TEACHER'], status: 'ACTIVE', createdAt: '2026-01-01T00:00:00Z' }
const api = (extra: Parameters<typeof mockApi>[0], rows: object[] = [minh]) =>
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me/permissions': () => json(200, { permissions: ['user.lock', 'rbac.manage'] }),
    '/api/admin/roles': () => json(200, [{ id: 3, code: 'TEACHER', name: 'Giáo viên', permissions: [], memberCount: 1, builtIn: true }]),
    '/api/admin/accounts?limit=20&page=1': () => json(200, { data: rows.map((r) => ({ ...r, email: 'mi***@x.vn' })), nextCursor: null, total: rows.length }),
    '/api/admin/users/2/account': () => json(200, minh),
    ...extra,
  })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('sửa tài khoản, đặt lại mật khẩu (FR-ADM-07)', () => {
  test('sửa chỉ gửi trường đã đổi; lỗi trùng hiện tại ô; vai trò hiện tên', async () => {
    const sent: unknown[] = []
    api({
      '/api/admin/users/2/account': (b) => {
        if (!b) return json(200, minh) // GET chi tiết
        sent.push(b)
        return sent.length === 1
          ? json(409, { error: { code: 'conflict', message: 'Email đã được sử dụng', details: { email: 'Email đã được sử dụng' } } })
          : json(200, { ...minh, email: 'moi@x.vn' })
      },
    })
    renderAt('/quan-tri/tai-khoan')
    const row = (await screen.findByRole('button', { name: 'Sửa Minh' })).closest('tr') as HTMLElement
    expect(await within(row).findByText('Giáo viên')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Sửa Minh' }))
    await screen.findByLabelText('Tên đăng nhập')
    const dialog = screen.getByRole('dialog', { name: 'Sửa thông tin tài khoản' })
    expect(within(dialog).getByLabelText('Email (không bắt buộc)')).toHaveValue('minh@x.vn') // bản đủ, không phải bản che của danh sách
    await userEvent.type(within(dialog).getByLabelText('Lý do · Bắt buộc'), 'Báo sai')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Lưu thay đổi' }))
    expect(await within(dialog).findByText('Bạn chưa thay đổi thông tin nào.')).toBeInTheDocument()
    expect(sent).toEqual([])

    const email = within(dialog).getByLabelText('Email (không bắt buộc)')
    await userEvent.clear(email)
    await userEvent.type(email, 'MOI@x.vn')
    expect(within(dialog).getByText(/phải xác thực email mới/)).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'Lưu thay đổi' }))
    expect(await within(dialog).findByText('Email đã được sử dụng')).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'Lưu thay đổi' }))
    expect(await screen.findByText('Đã lưu thông tin của Minh.')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(sent.at(-1)).toEqual({ email: 'moi@x.vn', reason: 'Báo sai' })
  })

  test('tên đăng nhập sai quy tắc, thiếu lý do thì không gửi', async () => {
    const sent: unknown[] = []
    api({ '/api/admin/users/2/account': (b) => (b && sent.push(b), json(200, minh)) })
    renderAt('/quan-tri/tai-khoan')
    await userEvent.click(await screen.findByRole('button', { name: 'Sửa Minh' }))
    const username = await screen.findByLabelText('Tên đăng nhập')
    await userEvent.clear(username)
    await userEvent.type(username, 'a b')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
    expect(await screen.findByText(/Tên đăng nhập gồm 3–30 ký tự/)).toBeInTheDocument()
    expect(screen.getByText('Vui lòng nhập lý do thay đổi')).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  test('sửa họ tên không gửi email; tải chi tiết lỗi thì báo và thử lại được', async () => {
    const sent: unknown[] = []
    let fail = true
    api({
      '/api/admin/users/2/account': (b) => {
        if (b) return (sent.push(b), json(200, minh))
        return fail ? json(500, { error: { code: 'x', message: 'Lỗi máy chủ' } }) : json(200, minh)
      },
    })
    renderAt('/quan-tri/tai-khoan')
    await userEvent.click(await screen.findByRole('button', { name: 'Sửa Minh' }))
    const retry = await screen.findByRole('button', { name: /Thử lại/ })
    fail = false
    await userEvent.click(retry)
    await userEvent.type(await screen.findByLabelText('Họ tên'), ' Anh')
    await userEvent.type(screen.getByLabelText('Lý do · Bắt buộc'), 'Đổi tên')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
    await waitFor(() => expect(sent).toEqual([{ displayName: 'Minh Anh', reason: 'Đổi tên' }]))
  })

  test('đặt lại mật khẩu: hiện mật khẩu một lần, đóng rồi mở lại thì không còn', async () => {
    let body: unknown
    api({
      '/api/admin/users/2/reset-password': (b) => {
        body = b
        return json(200, { username: 'minh', password: 'kX7mPq2wRt', expiresAt: null })
      },
    })
    renderAt('/quan-tri/tai-khoan')
    await userEvent.click(await screen.findByRole('button', { name: 'Đặt lại mật khẩu Minh' }))
    await userEvent.type(screen.getByLabelText('Lý do · Bắt buộc'), 'Quên')
    await userEvent.click(screen.getByRole('button', { name: 'Đặt lại mật khẩu' }))
    expect(await screen.findByText('kX7mPq2wRt')).toBeInTheDocument()
    expect(body).toEqual({ reason: 'Quên' })
    expect(screen.getByText(/đổi mật khẩu ở màn Bảo mật/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Đóng' }))
    await waitFor(() => expect(screen.queryByText('kX7mPq2wRt')).toBeNull())
    await userEvent.click(screen.getByRole('button', { name: 'Đặt lại mật khẩu Minh' }))
    expect(screen.queryByText('kX7mPq2wRt')).toBeNull()
  })

  test('không có nút với chính mình và tài khoản đã xóa; tài khoản khóa không có nút đặt lại mật khẩu', async () => {
    api({}, [{ ...minh, id: 1, displayName: 'Lan' }, { ...minh, id: 3, displayName: 'Hoa', status: 'LOCKED' }, { ...minh, id: 4, displayName: 'Tuan', status: 'DELETED' }])
    renderAt('/quan-tri/tai-khoan')
    expect(await screen.findByRole('button', { name: 'Sửa Hoa' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Đặt lại mật khẩu/ })).toBeNull()
    expect(screen.queryByRole('button', { name: /Sửa (Lan|Tuan)/ })).toBeNull()
  })
})
