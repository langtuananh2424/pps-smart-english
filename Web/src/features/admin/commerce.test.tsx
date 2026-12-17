import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Màn Gói bán (FR-COM-07, D-127) và Link kích hoạt (FR-COM-04).
const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }) })
const err = (status: number, code: string, message: string) => json(status, { error: { code, message } })
const reasonOf = (init?: RequestInit) => decodeURIComponent(new Headers(init?.headers).get('X-Audit-Reason') ?? '')

const levels = [
  { levelId: 11, levelTitle: 'Foundation', levelStatus: 'PUBLISHED', courseId: 1, courseTitle: 'IELTS', courseStatus: 'PUBLISHED', aiPeriod: 'WEEK', aiPeriodQuota: 20 },
  { levelId: 12, levelTitle: 'Advanced', levelStatus: 'DRAFT', courseId: 1, courseTitle: 'IELTS', courseStatus: 'PUBLISHED', aiPeriod: 'WEEK', aiPeriodQuota: 20 },
]
const product = (over = {}) => ({ id: 1, type: 'LEVEL', name: 'IELTS Foundation 6 tháng', priceVnd: 1490000, accessDays: 180, aiQuota: null, status: 'ACTIVE', levelIds: [11], inUse: false, ...over })
const addon = product({ id: 2, type: 'AI_ADDON', name: 'Thêm 50 lượt', priceVnd: 99000, accessDays: null, aiQuota: 50, levelIds: [] })
const productApi = (rows: unknown[]) => ({ '/api/admin/products': () => json(200, rows), '/api/admin/products/level-options': () => json(200, levels) })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('Gói bán', () => {
  test('nhóm gói theo khóa, hiện lượt AI định kỳ của khóa và cấp độ chưa có gói', async () => {
    mockApi({ ...base(['product.manage', 'activation.manage']), ...productApi([product(), addon]) })
    renderAt('/quan-tri/goi-ban')
    expect(await screen.findByRole('heading', { name: 'Gói bán', level: 1 })).toBeInTheDocument()
    const row = (await screen.findByText('IELTS Foundation 6 tháng')).closest('tr')!
    expect(row).toHaveTextContent('6 tháng')
    expect(row).toHaveTextContent('1.490.000 ₫')
    expect(row).toHaveTextContent('Đang bán')
    expect(screen.getByText('20 lượt/tuần')).toBeInTheDocument()
    expect(screen.getByText(/Cấp độ chưa có gói đang bán: Advanced \(bản nháp\)/)).toBeInTheDocument()
    expect(screen.getByText('Thêm 50 lượt').closest('tr')).toHaveTextContent('50 lượt')
    // menu Kinh doanh chỉ có mục người dùng được phép
    const sub = screen.getByRole('navigation', { name: 'Điều hướng quản trị' })
    expect(within(sub).getAllByRole('link').map((a) => a.textContent)).toEqual(['Gói bán', 'Trọng số lượt AI', 'Link kích hoạt'])
    expect(within(sub).getByRole('link', { name: 'Gói bán' })).toHaveAttribute('aria-current', 'page')
  })

  test('chưa có gói nào: trạng thái trống có nút tạo', async () => {
    mockApi({ ...base(['product.manage']), ...productApi([]) })
    renderAt('/quan-tri/goi-ban')
    expect(await screen.findByText('Chưa có gói bán nào')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: 'Tạo gói' }).length).toBeGreaterThan(0)
  })

  test('lỗi tải hiện nút thử lại', async () => {
    mockApi({ ...base(['product.manage']), '/api/admin/products': () => json(500), '/api/admin/products/level-options': () => json(200, levels) })
    renderAt('/quan-tri/goi-ban')
    expect(await screen.findByText(/Không thể tải gói bán/, {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Thử lại' })).toBeInTheDocument()
  })

  test('tạo gói khóa học: kiểm lỗi rồi gửi đúng dữ liệu', async () => {
    let body: unknown
    mockApi({
      ...base(['product.manage']),
      ...productApi([product()]),
      '/api/admin/products': (b, init) =>
        init?.method === 'POST'
          ? ((body = b), json(201, product({ id: 9, name: 'Advanced 1 tháng', levelIds: [12], accessDays: 30, priceVnd: 390000 })))
          : json(200, [product()]),
    })
    const user = userEvent.setup()
    renderAt('/quan-tri/goi-ban')
    await user.click(await screen.findByRole('button', { name: 'Tạo gói' }))
    const dialog = screen.getByRole('dialog', { name: 'Tạo gói bán' })
    await user.click(within(dialog).getByRole('button', { name: 'Tạo gói' }))
    expect(await within(dialog).findByText('Vui lòng chọn cấp độ')).toBeInTheDocument()
    expect(within(dialog).getByText('Vui lòng nhập tên gói')).toBeInTheDocument()

    await user.selectOptions(within(dialog).getByLabelText('Cấp độ'), '12')
    expect(within(dialog).getByText(/Cấp độ chưa xuất bản nên học viên chưa mua được/)).toBeInTheDocument()
    await user.type(within(dialog).getByLabelText('Tên gói'), 'Advanced 1 tháng')
    await user.type(within(dialog).getByLabelText('Giá (VND)'), '390000')
    expect(within(dialog).getByText('Hiển thị: 390.000 ₫')).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: '30 ngày' }))
    await user.click(within(dialog).getByRole('button', { name: 'Tạo gói' }))
    await waitFor(() => expect(body).toEqual({ type: 'LEVEL', name: 'Advanced 1 tháng', priceVnd: 390000, accessDays: 30, levelIds: [12] }))
    expect(await screen.findByText('Đã tạo gói "Advanced 1 tháng".')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  test('tạo gói trùng thời hạn hiện thông điệp máy chủ', async () => {
    mockApi({
      ...base(['product.manage']),
      ...productApi([]),
      '/api/admin/products': (_b, init) =>
        init?.method === 'POST' ? err(409, 'product_duplicate', 'Level này đã có gói đang bán với cùng thời hạn') : json(200, []),
    })
    const user = userEvent.setup()
    renderAt('/quan-tri/goi-ban')
    await user.click((await screen.findAllByRole('button', { name: 'Tạo gói' }))[0])
    const dialog = screen.getByRole('dialog', { name: 'Tạo gói bán' })
    await user.selectOptions(within(dialog).getByLabelText('Cấp độ'), '11')
    await user.type(within(dialog).getByLabelText('Tên gói'), 'Trùng')
    await user.type(within(dialog).getByLabelText('Giá (VND)'), '1000')
    await user.type(within(dialog).getByLabelText('Thời hạn (ngày)'), '180')
    await user.click(within(dialog).getByRole('button', { name: 'Tạo gói' }))
    expect(await within(dialog).findByText('Level này đã có gói đang bán với cùng thời hạn')).toBeInTheDocument()
  })

  test('đóng hộp thoại đang nhập dở thì hỏi lại trước', async () => {
    mockApi({ ...base(['product.manage']), ...productApi([]) })
    const confirm = vi.fn(() => false)
    vi.stubGlobal('confirm', confirm)
    const user = userEvent.setup()
    renderAt('/quan-tri/goi-ban')
    await user.click((await screen.findAllByRole('button', { name: 'Tạo gói' }))[0])
    const dialog = screen.getByRole('dialog', { name: 'Tạo gói bán' })
    // chưa nhập gì: đóng ngay, không hỏi
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(confirm).not.toHaveBeenCalled()

    await user.click(screen.getAllByRole('button', { name: 'Tạo gói' })[0])
    await user.type(within(screen.getByRole('dialog')).getByLabelText('Tên gói'), 'Nháp')
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Hủy' }))
    expect(confirm).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    confirm.mockReturnValue(true)
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Đóng hộp thoại' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(dialog).not.toBeInTheDocument()
  })

  test('sửa gói đã có người mua: khóa thời hạn, lý do bắt buộc, chỉ gửi trường đổi', async () => {
    let patch: unknown
    let reason = ''
    mockApi({
      ...base(['product.manage']),
      ...productApi([product({ inUse: true })]),
      '/api/admin/products/1': (b, init) => ((patch = b), (reason = reasonOf(init)), json(200, product({ inUse: true, priceVnd: 1290000 }))),
    })
    const user = userEvent.setup()
    renderAt('/quan-tri/goi-ban')
    await user.click(await screen.findByRole('button', { name: 'Thao tác gói IELTS Foundation 6 tháng' }))
    await user.click(await screen.findByRole('menuitem', { name: 'Sửa' }))
    const dialog = screen.getByRole('dialog', { name: 'Sửa gói bán' })
    expect(within(dialog).getByLabelText('Thời hạn (ngày)')).toHaveAttribute('readonly')
    expect(within(dialog).getByText(/không đổi được thời hạn/)).toBeInTheDocument()
    const price = within(dialog).getByLabelText('Giá (VND)')
    await user.clear(price)
    await user.type(price, '1290000')
    await user.click(within(dialog).getByRole('button', { name: 'Lưu thay đổi' }))
    expect(await within(dialog).findByText('Vui lòng nhập lý do thay đổi')).toBeInTheDocument()
    await user.type(within(dialog).getByLabelText('Lý do · Bắt buộc'), 'Giảm giá cuối năm')
    await user.click(within(dialog).getByRole('button', { name: 'Lưu thay đổi' }))
    await waitFor(() => expect(patch).toEqual({ priceVnd: 1290000 }))
    expect(reason).toBe('Giảm giá cuối năm')
    expect(await screen.findByText('Đã lưu gói "IELTS Foundation 6 tháng".')).toBeInTheDocument()
  })

  test('ngừng bán cần xác nhận kèm lý do', async () => {
    let patch: unknown
    mockApi({
      ...base(['product.manage']),
      ...productApi([product()]),
      '/api/admin/products/1': (b) => ((patch = b), json(200, product({ status: 'INACTIVE' }))),
    })
    const user = userEvent.setup()
    renderAt('/quan-tri/goi-ban')
    await user.click(await screen.findByRole('button', { name: 'Thao tác gói IELTS Foundation 6 tháng' }))
    await user.click(await screen.findByRole('menuitem', { name: 'Ngừng bán' }))
    const dialog = screen.getByRole('dialog', { name: 'Ngừng bán gói này?' })
    expect(within(dialog).getByText(/Người đã mua vẫn giữ quyền học/)).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Ngừng bán' }))
    expect(await within(dialog).findByText('Vui lòng nhập lý do thay đổi')).toBeInTheDocument()
    expect(patch).toBeUndefined()
    await user.type(within(dialog).getByLabelText('Lý do · Bắt buộc'), 'Hết đợt')
    await user.click(within(dialog).getByRole('button', { name: 'Ngừng bán' }))
    await waitFor(() => expect(patch).toEqual({ status: 'INACTIVE' }))
    expect(await screen.findByText('Đã ngừng bán gói "IELTS Foundation 6 tháng".')).toBeInTheDocument()
  })
})

const future = '2099-01-01T00:00:00Z'
const link = (id: number, over = {}) => ({ id, productId: 1, productName: 'IELTS Foundation 6 tháng', maxUses: 10, usedCount: 2, expiresAt: future, revokedAt: null, note: 'Lớp offline', createdAt: '2026-12-01T02:00:00Z', ...over })
const LINKS = '/api/admin/activation-links?limit=20&page=1'

describe('Link kích hoạt', () => {
  test('danh sách hiện trạng thái suy ra từ hạn, lượt và thu hồi', async () => {
    mockApi({
      ...base(['activation.manage']),
      [LINKS]: () =>
        json(200, {
          data: [link(4), link(3, { usedCount: 10 }), link(2, { expiresAt: '2020-01-01T00:00:00Z' }), link(1, { revokedAt: '2026-12-02T00:00:00Z' })],
          nextCursor: null,
        }),
    })
    renderAt('/quan-tri/link-kich-hoat')
    expect(await screen.findByRole('heading', { name: 'Link kích hoạt', level: 1 })).toBeInTheDocument()
    const rows = (await screen.findAllByRole('row')).slice(1)
    expect(rows.map((r) => within(r).getByText(/Đang dùng được|Hết lượt|Hết hạn|Đã thu hồi/).textContent)).toEqual(['Đang dùng được', 'Hết lượt', 'Hết hạn', 'Đã thu hồi'])
    expect(rows[0]).toHaveTextContent('2/10')
    expect(rows[0]).toHaveTextContent('Lớp offline')
    expect(within(rows[0]).getAllByRole('link')[0]).toHaveAttribute('href', '/quan-tri/link-kich-hoat/4')
  })

  test('chưa có link: trạng thái trống', async () => {
    mockApi({ ...base(['activation.manage']), [LINKS]: () => json(200, { data: [], nextCursor: null }) })
    renderAt('/quan-tri/link-kich-hoat')
    expect(await screen.findByText('Chưa có link kích hoạt nào')).toBeInTheDocument()
  })

  test('tìm theo tên gói hoặc ghi chú và sang trang', async () => {
    mockApi({
      ...base(['activation.manage']),
      [LINKS]: () => json(200, { data: [link(30)], nextCursor: null, total: 21 }),
      '/api/admin/activation-links?limit=20&page=2': () => json(200, { data: [link(1, { note: 'Trang hai' })], nextCursor: null, total: 21 }),
      '/api/admin/activation-links?q=offline&limit=20&page=1': () => json(200, { data: [], nextCursor: null, total: 0 }),
    })
    const user = userEvent.setup()
    renderAt('/quan-tri/link-kich-hoat')
    await user.click(await screen.findByRole('button', { name: 'Trang 2' }))
    expect(await screen.findByText('Trang hai')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Tìm link kích hoạt'), 'offline')
    expect(await screen.findByText('Không có link nào khớp từ khóa.')).toBeInTheDocument() // về trang 1, không báo "chưa có link"
  })

  test('tạo link: chọn gói, gửi đúng dữ liệu, hiện link một lần và sao chép được', async () => {
    let body: Record<string, unknown> | undefined
    mockApi({
      ...base(['activation.manage']),
      [LINKS]: () => json(200, { data: [], nextCursor: null }),
      '/api/admin/activation-links/product-options': () => json(200, [{ id: 1, name: 'IELTS Foundation 6 tháng', type: 'LEVEL', accessDays: 180, aiQuota: null }]),
      '/api/admin/activation-links': (b) => ((body = b as Record<string, unknown>), json(201, { id: 7, url: 'https://app.test/activate/abc123' })),
    })
    const user = userEvent.setup()
    const write = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue()
    renderAt('/quan-tri/link-kich-hoat')
    await user.click(await screen.findByRole('button', { name: 'Tạo link' }))
    const dialog = screen.getByRole('dialog', { name: 'Tạo link kích hoạt' })
    await user.click(await within(dialog).findByRole('button', { name: 'Tạo link' }))
    expect(await within(dialog).findByText('Vui lòng chọn gói được cấp')).toBeInTheDocument()
    await user.selectOptions(within(dialog).getByLabelText('Gói được cấp'), '1')
    expect(within(dialog).getByText(/Người dùng link nhận học 6 tháng/)).toBeInTheDocument()
    const uses = within(dialog).getByLabelText('Số lượt dùng tối đa')
    await user.clear(uses)
    await user.type(uses, '30')
    await user.type(within(dialog).getByLabelText(/Ghi chú/), 'Lớp tháng 12')
    await user.click(within(dialog).getByRole('button', { name: 'Tạo link' }))
    await waitFor(() => expect(body).toMatchObject({ productId: 1, maxUses: 30, note: 'Lớp tháng 12' }))
    expect(Date.parse(String(body!.expiresAt))).toBeGreaterThan(Date.now())

    const done = await screen.findByRole('dialog', { name: 'Đã tạo link kích hoạt' })
    expect(within(done).getByText(/Link chỉ hiện một lần/)).toBeInTheDocument()
    expect(within(done).getByLabelText('Link kích hoạt')).toHaveValue('https://app.test/activate/abc123')
    await user.click(within(done).getByRole('button', { name: 'Sao chép link' }))
    expect(write).toHaveBeenCalledWith('https://app.test/activate/abc123')
    expect(await within(done).findByText('Đã sao chép link.')).toBeInTheDocument()
  })

  test('không có gói đang bán thì không cho tạo link', async () => {
    mockApi({
      ...base(['activation.manage']),
      [LINKS]: () => json(200, { data: [], nextCursor: null }),
      '/api/admin/activation-links/product-options': () => json(200, []),
    })
    const user = userEvent.setup()
    renderAt('/quan-tri/link-kich-hoat')
    await user.click(await screen.findByRole('button', { name: 'Tạo link' }))
    expect(await screen.findByText(/Chưa có gói nào đang bán/)).toBeInTheDocument()
  })

  test('chi tiết link: ai đã dùng, thu hồi cần lý do', async () => {
    let reason = ''
    mockApi({
      ...base(['activation.manage', 'student.view']),
      '/api/admin/activation-links/4': () => json(200, link(4)),
      '/api/admin/activation-links/4/redemptions?limit=20': () =>
        json(200, { data: [{ id: 1, userId: 30, email: 'hv@example.com', displayName: 'Trần B', redeemedAt: '2026-12-03T03:00:00Z' }], nextCursor: null }),
      '/api/admin/activation-links/4/revoke': (_b, init) => ((reason = reasonOf(init)), json(200, { id: 4, revokedAt: '2026-12-12T00:00:00Z' })),
    })
    const user = userEvent.setup()
    renderAt('/quan-tri/link-kich-hoat/4')
    expect(await screen.findByRole('heading', { name: 'Link #4', level: 1 })).toBeInTheDocument()
    const who = (await screen.findByText('hv@example.com')).closest('tr')!
    expect(who).toHaveTextContent('Trần B')
    expect(within(who).getByRole('link', { name: 'Tra cứu học viên hv@example.com' })).toHaveAttribute('href', '/quan-tri/hoc-vien/30')
    expect(screen.getByText(/link chỉ hiện một lần lúc tạo/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Thu hồi link' }))
    const dialog = screen.getByRole('dialog', { name: 'Thu hồi link kích hoạt?' })
    await user.click(within(dialog).getByRole('button', { name: 'Thu hồi link' }))
    expect(await within(dialog).findByText('Vui lòng nhập lý do thay đổi')).toBeInTheDocument()
    await user.type(within(dialog).getByLabelText('Lý do · Bắt buộc'), 'Lộ link ra ngoài')
    await user.click(within(dialog).getByRole('button', { name: 'Thu hồi link' }))
    await waitFor(() => expect(reason).toBe('Lộ link ra ngoài'))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  test('chi tiết link không tồn tại', async () => {
    mockApi({ ...base(['activation.manage']), '/api/admin/activation-links/99': () => err(404, 'activation_link_not_found', 'Không tìm thấy link kích hoạt') })
    renderAt('/quan-tri/link-kich-hoat/99')
    expect(await screen.findByText('Không tìm thấy link kích hoạt.')).toBeInTheDocument()
  })

  test('thiếu quyền activation.manage: chi tiết bị chặn, không gọi API', async () => {
    const calls = mockApi(base(['product.manage']))
    renderAt('/quan-tri/link-kich-hoat/4')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    expect(calls.some((c) => c.startsWith('/api/admin/activation-links'))).toBe(false)
  })
})

describe('Trọng số lượt AI (D-32)', () => {
  const weights = { REFLEX_SET: 1, REWRITE_SET: 1, SPEAKING_PART: 2, WRITING_TASK1: 2, WRITING_TASK2: 3 }

  test('hiện tên dễ hiểu theo thứ tự, chỉ gửi ô đã đổi và báo đã lưu', async () => {
    const sent: unknown[] = []
    mockApi({
      ...base(['product.manage']),
      '/api/admin/ai-weights': (body) => {
        if (body) sent.push(body)
        return json(200, { weights: body ? { ...weights, ...(body as { weights: object }).weights } : weights })
      },
    })
    renderAt('/quan-tri/trong-so-ai')
    expect(await screen.findByRole('heading', { name: 'Trọng số lượt AI', level: 1 })).toBeInTheDocument()
    const task2 = await screen.findByLabelText('Writing Task 2')
    expect(task2).toHaveValue(3)
    expect(screen.getByRole('button', { name: 'Lưu trọng số' })).toBeDisabled()
    await userEvent.clear(task2)
    await userEvent.type(task2, '4')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu trọng số' }))
    expect(await screen.findByRole('status')).toHaveTextContent('Đã lưu')
    expect(sent).toEqual([{ weights: { WRITING_TASK2: 4 } }])
  })

  test('số ngoài 1..20 báo lỗi ngay tại ô, không gửi', async () => {
    const calls = mockApi({ ...base(['product.manage']), '/api/admin/ai-weights': () => json(200, { weights }) })
    renderAt('/quan-tri/trong-so-ai')
    const speaking = await screen.findByLabelText('Speaking')
    await userEvent.clear(speaking)
    await userEvent.type(speaking, '25')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu trọng số' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Nhập số nguyên từ 1 đến 20')
    expect(speaking).toHaveAttribute('aria-invalid', 'true')
    expect(calls.filter((c) => c === '/api/admin/ai-weights')).toHaveLength(1)
  })
})
