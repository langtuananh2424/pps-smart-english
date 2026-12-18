import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const ADMIN = ['rbac.manage', 'audit.view', 'report.view', 'product.manage', 'activation.manage', 'cms.content']
const perms = (list: string[]) => () => json(200, { permissions: list })
const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': perms(list) })
const err = (status: number, code: string, message: string) => json(status, { error: { code, message } })

const catalog = [
  { code: 'cms.content', module: 'CMS', description: 'Soạn nội dung khóa học' },
  { code: 'report.view', module: 'CMS', description: 'Xem dashboard' },
]
const editor = { id: 2, code: 'EDITOR', name: 'Biên tập viên', permissions: ['cms.content'], memberCount: 3, builtIn: true }
const custom = { id: 9, code: 'COLLAB', name: 'Cộng tác viên', permissions: ['cms.content'], memberCount: 0, builtIn: false }
const adminRole = { id: 1, code: 'ADMIN', name: 'Admin', permissions: ['rbac.manage', 'cms.content'], memberCount: 1, builtIn: true }

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

const menu = () => screen.queryByRole('navigation', { name: 'Điều hướng quản trị' })
const reasonBox = () => screen.getByLabelText('Lý do · Bắt buộc')

describe('khung quản trị và quyền', () => {
  test('admin thấy đủ menu, index chuyển tới mục đầu đã hoàn thiện có quyền', async () => {
    mockApi(base(ADMIN))
    const router = renderAt('/quan-tri')
    expect(await screen.findByRole('heading', { name: 'Tổng quan', level: 1 })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/quan-tri/tong-quan')
    expect((await within(menu()!).findAllByRole('button')).map((b) => b.textContent)).toEqual(['Kinh doanh', 'Thiết lập', 'CMS'])
    // nhóm chứa trang hiện tại tự mở, các nhóm khác đóng
    expect((await within(menu()!).findAllByRole('link')).map((a) => a.textContent)).toEqual(['Tổng quan', 'Gói bán', 'Trọng số lượt AI', 'Link kích hoạt'])
    await userEvent.setup().click(within(menu()!).getByRole('button', { name: 'Thiết lập' }))
    expect(within(menu()!).getByRole('link', { name: 'Vai trò & Quyền' })).toHaveAttribute('href', '/quan-tri/vai-tro')
  })

  test('giám đốc chỉ thấy Thiết lập và tab Nhật ký; gõ thẳng URL vai trò bị chặn mà không gọi API', async () => {
    const calls = mockApi({ ...base(['audit.view']), '/api/admin/audit-logs?limit=50': () => json(200, { data: [], nextCursor: null }) })
    const router = renderAt('/quan-tri')
    expect(await screen.findByRole('heading', { name: 'Nhật ký thao tác' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/quan-tri/nhat-ky')
    expect((await within(menu()!).findAllByRole('button')).map((b) => b.textContent)).toEqual(['Thiết lập'])
    expect(within(menu()!).getAllByRole('link').map((a) => a.textContent)).toEqual(['Nhật ký thao tác'])

    await act(() => router.navigate('/quan-tri/vai-tro'))
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    expect(calls.some((c) => c.startsWith('/api/admin/roles'))).toBe(false)
    expect(router.state.location.pathname).toBe('/quan-tri/vai-tro')
  })

  test('học viên không có quyền nào: menu trống và trang 403', async () => {
    mockApi(base([]))
    renderAt('/quan-tri')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    expect(within(menu()!).queryAllByRole('link')).toHaveLength(0)
  })
})

describe('vai trò', () => {
  test('danh sách vai trò hiện số quyền và số người', async () => {
    mockApi({ ...base(ADMIN), '/api/admin/roles': () => json(200, [adminRole, editor]) })
    renderAt('/quan-tri/vai-tro')
    const opener = await screen.findByRole('button', { name: /^Biên tập viên/ })
    const cells = within(opener.closest('tr')!).getAllByRole('cell')
    expect(cells[1]).toHaveTextContent('Mặc định')
    expect(cells[2]).toHaveTextContent('1') // Số quyền
    expect(cells[3]).toHaveTextContent('3') // Số người
    expect(screen.getByRole('button', { name: 'Tạo vai trò' })).toBeInTheDocument()
  })

  test('lưu tên và quyền vai trò gửi đúng body và header lý do; thiếu lý do thì không gửi', async () => {
    let body: unknown
    let reason: string | null = null
    let puts = 0
    mockApi({
      ...base(ADMIN),
      '/api/admin/roles': () => json(200, [editor]),
      '/api/admin/permissions': () => json(200, catalog),
      '/api/admin/roles/2': (b, init) => {
        puts++
        body = b
        reason = new Headers(init?.headers).get('X-Audit-Reason')
        return json(200, { ...editor, permissions: ['cms.content', 'report.view'] })
      },
    })
    renderAt('/quan-tri/vai-tro')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Sửa tên và quyền Biên tập viên' }))
    await user.click(await screen.findByRole('checkbox', { name: 'report.view' }))
    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
    expect(await screen.findByText('Vui lòng nhập lý do thay đổi')).toBeInTheDocument()
    expect(puts).toBe(0)

    await user.clear(screen.getByLabelText('Tên vai trò'))
    await user.type(screen.getByLabelText('Tên vai trò'), 'Biên soạn')
    await user.type(reasonBox(), 'Cấp quyền xem báo cáo')
    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
    expect(await screen.findByText('Đã lưu vai trò “Biên soạn”.')).toBeInTheDocument()
    expect(body).toEqual({ name: 'Biên soạn', permissions: ['cms.content', 'report.view'] })
    expect(decodeURIComponent(reason!)).toBe('Cấp quyền xem báo cáo')
    expect(reason).not.toMatch(/[^\x20-\x7e]/)
  })

  test('409 last_admin hiện khối Quyền quản trị cuối cùng, quay lại thì về form', async () => {
    mockApi({
      ...base(ADMIN),
      '/api/admin/roles': () => json(200, [adminRole]),
      '/api/admin/permissions': () => json(200, catalog),
      '/api/admin/roles/1': () => err(409, 'last_admin', 'x'),
    })
    renderAt('/quan-tri/vai-tro')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Sửa tên và quyền Admin' }))
    await user.click(await screen.findByRole('checkbox', { name: 'cms.content' }))
    await user.type(reasonBox(), 'Thử gỡ')
    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
    expect(await screen.findByRole('heading', { name: 'Không thể gỡ quyền quản trị cuối cùng' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Quay lại phân quyền' }))
    expect(await screen.findByRole('button', { name: 'Lưu thay đổi' })).toBeInTheDocument()
  })

  test('bấm tên vai trò thì mở hộp thoại xem, chỉ liệt kê quyền đang bật, không rời trang', async () => {
    mockApi({ ...base(ADMIN), '/api/admin/roles': () => json(200, [editor]), '/api/admin/permissions': () => json(200, catalog) })
    const router = renderAt('/quan-tri/vai-tro')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: /^Biên tập viên/ }))
    const dialog = within(await screen.findByRole('dialog', { name: 'Biên tập viên' }))
    expect(await dialog.findByText('Soạn nội dung khóa học')).toBeInTheDocument()
    expect(dialog.queryByText('Xem dashboard')).not.toBeInTheDocument()
    expect(dialog.queryByRole('checkbox')).not.toBeInTheDocument()
    expect(dialog.queryByRole('button', { name: /Sửa/ })).not.toBeInTheDocument()
    await user.click(dialog.getByRole('button', { name: 'Đóng' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/quan-tri/vai-tro')
  })

  test('bấm số người thì hiện danh sách tài khoản mang vai trò; vai trò 0 người không bấm được', async () => {
    const urls: string[] = []
    const row = { email: null, roles: ['EDITOR'], createdAt: '2026-12-01T00:00:00Z' }
    mockApi({ ...base(ADMIN), '/api/admin/roles': () => json(200, [editor, custom]) })
    const inner = globalThis.fetch
    vi.stubGlobal('fetch', (input: RequestInfo | URL, init?: RequestInit) => {
      if (!String(input).includes('/admin/accounts')) return inner(input, init)
      urls.push(String(input))
      return Promise.resolve(
        json(200, {
          data: [
            { ...row, id: 5, username: 'lan.bt', displayName: 'Lan', status: 'ACTIVE' },
            { ...row, id: 4, username: 'hung.bt', displayName: null, status: 'LOCKED' },
          ],
          nextCursor: null,
          total: 2,
        }),
      )
    })
    renderAt('/quan-tri/vai-tro')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Xem 3 người mang vai trò Biên tập viên' }))
    const dialog = within(await screen.findByRole('dialog', { name: 'Người mang vai trò “Biên tập viên”' }))
    expect(await dialog.findByText('lan.bt')).toBeInTheDocument()
    expect(dialog.getByText('Lan')).toBeInTheDocument()
    expect(dialog.getByText('Chưa có tên')).toBeInTheDocument()
    expect(dialog.getByText('Đã khóa')).toBeInTheDocument()
    expect(urls[0]).toContain('role=EDITOR')
    expect(screen.queryByRole('button', { name: /người mang vai trò Cộng tác viên/ })).not.toBeInTheDocument()
  })

  test('bấm Xóa ở vai trò mặc định thì chỉ báo lý do, không cho xóa', async () => {
    mockApi({ ...base(ADMIN), '/api/admin/roles': () => json(200, [editor]) })
    renderAt('/quan-tri/vai-tro')
    const user = userEvent.setup()
    expect(await screen.findByRole('button', { name: 'Sửa tên và quyền Biên tập viên' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Xóa vai trò Biên tập viên' }))
    const dialog = within(await screen.findByRole('dialog'))
    expect(dialog.getByText(/vai trò mặc định/)).toBeInTheDocument()
    expect(dialog.queryByRole('button', { name: 'Xóa vai trò' })).not.toBeInTheDocument()
  })

  test('xóa vai trò tự tạo: bắt buộc lý do, gửi DELETE rồi báo đã xóa', async () => {
    let list = [editor, custom]
    const sent: (string | undefined)[] = []
    mockApi({
      ...base(ADMIN),
      '/api/admin/roles': () => json(200, list),
      '/api/admin/roles/9': (_b, init) => {
        sent.push(init?.method)
        list = [editor]
        return new Response(null, { status: 204 })
      },
    })
    renderAt('/quan-tri/vai-tro')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Xóa vai trò Cộng tác viên' }))
    const dialog = within(await screen.findByRole('dialog'))
    await user.click(dialog.getByRole('button', { name: 'Xóa vai trò' }))
    expect(await dialog.findByText('Vui lòng nhập lý do thay đổi')).toBeInTheDocument()
    expect(sent).toEqual([])
    await user.type(dialog.getByLabelText(/Lý do/), 'Không dùng nữa')
    await user.click(dialog.getByRole('button', { name: 'Xóa vai trò' }))
    expect(await screen.findByText('Đã xóa vai trò “Cộng tác viên”.')).toBeInTheDocument()
    expect(sent).toEqual(['DELETE'])
    expect(screen.queryByRole('button', { name: /^Cộng tác viên/ })).not.toBeInTheDocument()
  })

  test('vai trò còn người thì bấm Xóa chỉ hướng dẫn gỡ', async () => {
    mockApi({ ...base(ADMIN), '/api/admin/roles': () => json(200, [{ ...custom, memberCount: 2 }]) })
    renderAt('/quan-tri/vai-tro')
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Xóa vai trò Cộng tác viên' }))
    const blocked = within(await screen.findByRole('dialog'))
    expect(blocked.getByText(/Còn 2 người/)).toBeInTheDocument()
    expect(blocked.queryByRole('button', { name: 'Xóa vai trò' })).not.toBeInTheDocument()
  })

  test('đóng hộp thoại sửa khi vừa tick quyền thì hỏi lại; chưa đổi gì thì không gửi', async () => {
    const calls = mockApi({ ...base(ADMIN), '/api/admin/roles': () => json(200, [editor]), '/api/admin/permissions': () => json(200, catalog) })
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
    renderAt('/quan-tri/vai-tro')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Sửa tên và quyền Biên tập viên' }))
    const box = await screen.findByRole('checkbox', { name: 'report.view' })
    await user.click(box)
    await user.click(screen.getByRole('button', { name: 'Hủy' }))
    expect(confirm).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await user.click(box)
    await user.type(reasonBox(), 'Thử')
    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
    expect(await screen.findByText('Bạn chưa thay đổi thông tin nào.')).toBeInTheDocument()
    expect(JSON.stringify(calls)).not.toContain('/api/admin/roles/2')
    confirm.mockRestore()
  })

  test('tạo vai trò: gửi mã, tên, quyền rồi đóng và báo đã tạo', async () => {
    const bodies: unknown[] = []
    mockApi({
      ...base(ADMIN),
      '/api/admin/permissions': () => json(200, catalog),
      '/api/admin/roles': (b, init) => (init?.method === 'POST' ? (bodies.push(b), json(201, custom)) : json(200, [editor])),
    })
    renderAt('/quan-tri/vai-tro')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Tạo vai trò' }))
    const dialog = within(await screen.findByRole('dialog', { name: 'Tạo vai trò' }))
    await user.type(dialog.getByLabelText('Mã vai trò'), 'COLLAB')
    await user.type(dialog.getByLabelText('Tên vai trò'), 'Cộng tác viên')
    await user.click(await dialog.findByRole('checkbox', { name: 'cms.content' }))
    await user.type(reasonBox(), 'Cần thêm')
    await user.click(dialog.getByRole('button', { name: 'Tạo vai trò' }))
    expect(await screen.findByText('Đã tạo vai trò “Cộng tác viên”.')).toBeInTheDocument()
    expect(bodies).toEqual([{ code: 'COLLAB', name: 'Cộng tác viên', permissions: ['cms.content'] }])
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  test('tạo vai trò: 409 role_taken hiện thông báo tại form', async () => {
    mockApi({
      ...base(ADMIN),
      '/api/admin/permissions': () => json(200, catalog),
      '/api/admin/roles': () => err(409, 'role_taken', 'Mã role đã được dùng'),
    })
    renderAt('/quan-tri/vai-tro')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Tạo vai trò' }))
    const dialog = within(await screen.findByRole('dialog', { name: 'Tạo vai trò' }))
    await user.type(await screen.findByLabelText('Mã vai trò'), 'EDITOR')
    await user.type(screen.getByLabelText('Tên vai trò'), 'Biên tập')
    await user.type(reasonBox(), 'Tạo mới')
    await user.click(dialog.getByRole('button', { name: 'Tạo vai trò' }))
    expect(await dialog.findByText('Mã role đã được dùng')).toBeInTheDocument()
  })
})

describe('quyền theo nhân sự', () => {
  test('thêm quyền riêng không hết hạn gửi đúng body', async () => {
    let body: unknown
    mockApi({
      ...base(ADMIN),
      '/api/admin/users?limit=20&page=1': () => json(200, { data: [{ id: 5, username: 'hoa', email: null, displayName: 'Hoa', roles: ['EDITOR'] }], nextCursor: null, total: 1 }),
      '/api/admin/users/5/access': () => json(200, { userId: 5, roles: ['EDITOR'], overrides: [], effective: ['cms.content'] }),
      '/api/admin/roles': () => json(200, [editor]),
      '/api/admin/permissions': () => json(200, catalog),
      '/api/admin/users/5/permissions/report.view': (b) => ((body = b), json(200, { userId: 5, roles: ['EDITOR'], overrides: [], effective: [] })),
    })
    renderAt('/quan-tri/nhan-su')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Phân quyền Hoa' }))
    expect(await screen.findByRole('button', { name: 'Gỡ vai trò Biên tập viên' })).toBeInTheDocument()
    await user.selectOptions(await screen.findByLabelText('Quyền'), 'Xem dashboard')
    await user.click(screen.getByRole('button', { name: 'Thêm quyền riêng' }))
    expect(await screen.findByText('Vui lòng nhập lý do thay đổi')).toBeInTheDocument()
    expect(body).toBeUndefined()
    await user.type(reasonBox(), 'Hỗ trợ tạm')
    await user.click(screen.getByRole('button', { name: 'Thêm quyền riêng' }))
    await waitFor(() => expect(body).toEqual({ effect: 'GRANT', expiresAt: null }))
    expect(await screen.findByText('Đã lưu quyền.')).toBeInTheDocument()
    expect(screen.getByRole('dialog', { name: 'Phân quyền “Hoa”' })).toBeInTheDocument() // còn mở để làm tiếp
  })

  const hoa = { id: 5, username: 'hoa', email: null, displayName: 'Hoa', roles: ['EDITOR'], status: 'ACTIVE' }
  const staffList = (rows: object[]) => ({ '/api/admin/users?limit=20&page=1': () => json(200, { data: rows, nextCursor: null, total: rows.length }) })

  test('tạo nhân sự: bắt buộc vai trò, không có vai trò Học sinh, hiện mật khẩu một lần', async () => {
    const bodies: unknown[] = []
    mockApi({
      ...base(ADMIN),
      ...staffList([hoa]),
      '/api/admin/roles': () => json(200, [{ ...editor, id: 7, code: 'STUDENT', name: 'Học sinh' }, editor, adminRole]),
      '/api/admin/users': (b) => (bodies.push(b), json(201, { id: 8, username: 'lan.nguyen', password: 'matkhau-thu' })),
    })
    renderAt('/quan-tri/nhan-su')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Tạo nhân sự' }))
    const dialog = within(await screen.findByRole('dialog', { name: 'Tạo nhân sự' }))
    await user.type(dialog.getByLabelText('Họ tên'), 'Lan')
    await user.type(dialog.getByLabelText('Tên đăng nhập'), 'Lan.Nguyen')
    await user.type(dialog.getByLabelText('Lý do · Bắt buộc'), 'Người mới')
    await user.click(dialog.getByRole('button', { name: 'Tạo nhân sự' }))
    expect(await dialog.findByText('Chọn ít nhất một vai trò')).toBeInTheDocument()
    expect(dialog.queryByRole('checkbox', { name: 'Học sinh' })).not.toBeInTheDocument()
    await user.click(dialog.getByRole('checkbox', { name: 'Biên tập viên' }))
    await user.click(dialog.getByRole('button', { name: 'Tạo nhân sự' }))
    const result = within(await screen.findByRole('dialog', { name: 'Đã tạo nhân sự' }))
    expect(result.getByText('matkhau-thu')).toBeInTheDocument()
    expect(bodies).toEqual([{ displayName: 'Lan', username: 'lan.nguyen', email: '', roleCodes: ['EDITOR'], reason: 'Người mới' }])
    await user.click(result.getByRole('button', { name: 'Đóng' }))
    expect(screen.queryByText('matkhau-thu')).not.toBeInTheDocument()
  })
})

describe('nhật ký', () => {
  const entry = (id: number, extra = {}) => ({
    id,
    actorId: 1,
    actorEmail: 'a@x.vn',
    actorName: 'Lan',
    action: 'UPDATE',
    targetType: 'ROLE',
    targetId: '2',
    before: { permissions: ['a'] },
    after: { permissions: ['a', 'b'] },
    reason: 'Đổi quyền',
    createdAt: '2026-11-20T03:00:00Z',
    ...extra,
  })

  test('gửi đúng tham số lọc, tải thêm theo cursor và xem Trước/Sau', async () => {
    const calls = mockApi({
      ...base(ADMIN),
      '/api/admin/users?limit=100': () => json(200, { data: [{ id: 1, email: 'a@x.vn', displayName: 'Lan', roles: ['ADMIN'] }], nextCursor: null }),
      '/api/admin/audit-logs?limit=50': () => json(200, { data: [entry(10)], nextCursor: 'c1' }),
      '/api/admin/audit-logs?limit=50&cursor=c1': () => json(200, { data: [entry(9, { action: 'CREATE' })], nextCursor: null }),
      '/api/admin/audit-logs?actorId=1&targetType=ROLE&targetId=2&from=2026-11-01&to=2026-11-30&limit=50': () => json(200, { data: [], nextCursor: null }),
    })
    renderAt('/quan-tri/nhat-ky')
    const user = userEvent.setup()
    expect(await screen.findByText('UPDATE')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /UPDATE/ }))
    expect(screen.getByRole('region', { name: 'Sau' })).toHaveTextContent('"b"')
    expect(screen.getByRole('region', { name: 'Trước' })).not.toHaveTextContent('"b"')

    await user.click(screen.getByRole('button', { name: 'Tải thêm' }))
    expect(await screen.findByText('CREATE')).toBeInTheDocument()

    await user.selectOptions(await screen.findByLabelText('Người thực hiện'), '1')
    await user.type(screen.getByLabelText('Loại đối tượng'), 'ROLE')
    await user.type(screen.getByLabelText('Mã đối tượng'), '2')
    await user.type(screen.getByLabelText('Từ ngày'), '2026-11-01')
    await user.type(screen.getByLabelText('Đến ngày'), '2026-11-30')
    expect(await screen.findByText('Chưa có bản ghi nào.')).toBeInTheDocument()
    expect(calls).toContain('/api/admin/audit-logs?actorId=1&targetType=ROLE&targetId=2&from=2026-11-01&to=2026-11-30&limit=50')
  })
})

describe('tách navbar học viên / nhân sự và nút swap (Phương án A)', () => {
  test('học viên thuần trên AppShell không thấy nút Swap nhưng vẫn thấy Đăng xuất', async () => {
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/permissions': () => json(200, { permissions: ['learn.access'] }),
      '/api/me': () => json(200, { id: 1, displayName: 'Lan' }),
      '/api/me/courses': () => json(200, []),
    })
    renderAt('/ho-so')
    const nav = await screen.findByRole('navigation', { name: 'Điều hướng chính' })
    expect(within(nav).queryByRole('link', { name: /Quản trị|Giảng dạy|Giáo vụ/ })).toBeNull()
    expect(screen.queryByRole('link', { name: /Đổi sang giao diện/ })).toBeNull()
    expect(screen.getAllByRole('button', { name: 'Đăng xuất' }).length).toBeGreaterThan(0)
  })

  test('admin trên AppShell giữ 6 mục học viên, có nút Swap sang Quản trị và Đăng xuất về /dang-nhap sạch', async () => {
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/auth/logout': () => json(204),
      '/api/me/permissions': () => json(200, { permissions: [...ADMIN, 'learn.access'] }),
      '/api/me': () => json(200, { id: 1, displayName: 'Admin' }),
      '/api/me/courses': () => json(200, []),
    })
    const router = renderAt('/ho-so')
    const nav = await screen.findByRole('navigation', { name: 'Điều hướng chính' })
    const links = within(nav).getAllByRole('link').map((a) => a.getAttribute('href'))
    expect(links).toEqual(['/', '/khoa-hoc', '/bai-giang', '/bai-tap', '/ho-so', '/cai-dat'])
    const swap = await screen.findByRole('link', { name: 'Đổi sang giao diện Quản trị' })
    expect(swap).toHaveAttribute('href', '/quan-tri')

    await userEvent.setup().click(screen.getAllByRole('button', { name: 'Đăng xuất' })[0])
    await waitFor(() => expect(router.state.location.pathname).toBe('/dang-nhap'))
    expect(router.state.location.search).toBe('')
  })

  test('giáo viên thuần vào / bị chuyển về /giang-day, chỉ thấy Giảng dạy và không có nút Swap về Học viên', async () => {
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/permissions': () => json(200, { permissions: ['class.teach', 'student.view', 'regrade.manage'] }),
      '/api/teaching/classes': () => json(200, []),
    })
    const router = renderAt('/')
    expect(await screen.findByRole('heading', { name: 'Lớp của tôi' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/giang-day')
    const nav = screen.getByRole('navigation', { name: 'Điều hướng giảng dạy' })
    expect((await within(nav).findAllByRole('link')).map((a) => a.textContent)).toEqual(['Lớp của tôi', 'Lịch dạy', 'Bài đã giao'])
    expect(within(nav).getAllByRole('button').map((b) => b.textContent)).toEqual(['Giảng dạy', 'Vận hành'])
    expect(screen.queryByRole('link', { name: /Học viên/ })).toBeNull()
  })

  test('học viên vào thẳng /giang-day bị chặn tại frontend', async () => {
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/permissions': () => json(200, { permissions: ['learn.access'] }),
    })
    renderAt('/giang-day')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  })
})
