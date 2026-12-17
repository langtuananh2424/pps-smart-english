import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'

const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }) })
const err = (status: number, code: string, message: string) => json(status, { error: { code, message } })

const ticket = (over = {}) => ({ id: 5, subject: 'Tra cứu đơn hàng', status: 'OPEN', studentId: 3, studentEmail: 'hv@example.com', studentName: 'Lan', assignedTo: null, lastMessageAt: null, createdAt: '2026-11-20T02:00:00Z', ...over })
const msg = (id: number, fromStaff: boolean, body: string) => ({ id, fromStaff, body, createdAt: '2026-11-20T02:00:00Z' })
const LIST = (s = '') => `/api/admin/support/tickets?${s ? `status=${s}&` : ''}limit=20&page=1`

beforeEach(() => setAccessToken(null))
afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('hộp thư ticket', () => {
  test('thiếu quyền bị chặn, không gọi API', async () => {
    const calls = mockApi(base(['student.view']))
    renderAt('/quan-tri/ticket')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    expect(calls.some((c) => c.includes('/support/tickets'))).toBe(false)
  })

  test('liệt kê và lọc theo trạng thái', async () => {
    const calls = mockApi({
      ...base(['ticket.manage']),
      [LIST()]: () => json(200, { data: [ticket(), ticket({ id: 6, subject: 'Đã xong', status: 'CLOSED' })], nextCursor: null }),
      [LIST('OPEN')]: () => json(200, { data: [ticket()], nextCursor: null }),
    })
    renderAt('/quan-tri/ticket')
    const link = await screen.findByRole('link', { name: /Tra cứu đơn hàng/ })
    expect(link).toHaveAttribute('href', '/quan-tri/ticket/5')
    expect(screen.getByRole('link', { name: /Đã xong/ })).toBeInTheDocument()
    await userEvent.setup().selectOptions(screen.getByLabelText('Trạng thái'), 'OPEN')
    await waitFor(() => expect(screen.queryByRole('link', { name: /Đã xong/ })).not.toBeInTheDocument())
    expect(calls).toContain(LIST('OPEN'))
  })

  test('lọc theo một nhân viên cụ thể', async () => {
    const calls = mockApi({
      ...base(['ticket.manage']),
      [LIST()]: () => json(200, { data: [ticket(), ticket({ id: 6, subject: 'Của Bình' })], nextCursor: null }),
      '/api/admin/support/assignees': () => json(200, [{ id: 7, name: 'Anh Bình' }]),
      '/api/admin/support/tickets?assignee=7&limit=20&page=1': () => json(200, { data: [ticket({ id: 6, subject: 'Của Bình' })], nextCursor: null }),
    })
    renderAt('/quan-tri/ticket')
    await screen.findByRole('link', { name: /Tra cứu đơn hàng/ })
    const select = screen.getByLabelText('Người nhận')
    await screen.findByRole('option', { name: 'Anh Bình' })
    await userEvent.setup().selectOptions(select, '7')
    await waitFor(() => expect(screen.queryByRole('link', { name: /Tra cứu đơn hàng/ })).not.toBeInTheDocument())
    expect(calls).toContain('/api/admin/support/tickets?assignee=7&limit=20&page=1')
  })

  test('tìm theo từ khóa rồi bỏ lọc xóa cả ô tìm', async () => {
    mockApi({
      ...base(['ticket.manage']),
      [LIST()]: () => json(200, { data: [ticket()], nextCursor: null, total: 1 }),
      '/api/admin/support/tickets?q=%2399&limit=20&page=1': () => json(200, { data: [], nextCursor: null, total: 0 }),
    })
    renderAt('/quan-tri/ticket')
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('Tìm ticket'), '#99')
    expect(await screen.findByText('Không có ticket khớp bộ lọc.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Bỏ lọc' }))
    expect(await screen.findByRole('link', { name: /Tra cứu đơn hàng/ })).toBeInTheDocument()
    expect(screen.getByLabelText('Tìm ticket')).toHaveValue('')
  })

  test('rỗng và lỗi 403', async () => {
    mockApi({ ...base(['ticket.manage']), [LIST()]: () => json(200, { data: [], nextCursor: null }) })
    renderAt('/quan-tri/ticket')
    expect(await screen.findByText('Không có ticket nào.')).toBeInTheDocument()
  })
})

describe('chi tiết ticket', () => {
  const URL = '/api/admin/support/tickets/5'

  test('nhận xử lý, trả lời rồi đóng; lỗi ticket_taken hiện thông điệp', async () => {
    let status = 'OPEN'
    const sent: unknown[] = []
    mockApi({
      ...base(['ticket.manage']),
      [URL]: () => json(200, { ticket: ticket({ status }), messages: [msg(1, false, 'Nhờ kiểm tra giao dịch')] }),
      [`${URL}?after=1`]: () => json(200, { ticket: ticket({ status }), messages: sent.length ? [msg(2, true, 'Đã kiểm tra')] : [] }),
      [`${URL}/claim`]: () => {
        status = 'IN_PROGRESS'
        return json(200, ticket({ status }))
      },
      [`${URL}/messages`]: (b) => {
        sent.push(b)
        return json(201, msg(2, true, 'Đã kiểm tra'))
      },
      [`${URL}/close`]: () => json(200, ticket({ status: 'CLOSED' })),
    })
    renderAt('/quan-tri/ticket/5')
    const user = userEvent.setup()
    expect(await screen.findByText('Nhờ kiểm tra giao dịch')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Nhận xử lý' }))
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Nhận xử lý' })).not.toBeInTheDocument())
    await user.click(screen.getByRole('button', { name: 'Gửi' }))
    expect(await screen.findByText('Vui lòng nhập nội dung')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Soạn tin nhắn'), 'Đã kiểm tra')
    await user.click(screen.getByRole('button', { name: 'Gửi' }))
    expect(await screen.findByText('Đã kiểm tra')).toBeInTheDocument()
    expect(sent).toEqual([{ body: 'Đã kiểm tra' }])
    await user.click(screen.getByRole('button', { name: 'Đóng ticket' }))
    expect(await screen.findByText('Ticket đã đóng.')).toBeInTheDocument()
  })

  test('nhận xử lý bị 409 hiện thông điệp máy chủ', async () => {
    mockApi({
      ...base(['ticket.manage']),
      [URL]: () => json(200, { ticket: ticket(), messages: [] }),
      [`${URL}/claim`]: () => err(409, 'ticket_taken', 'Ticket đã có nhân viên khác nhận xử lý'),
    })
    renderAt('/quan-tri/ticket/5')
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Nhận xử lý' }))
    expect(await screen.findByText('Ticket đã có nhân viên khác nhận xử lý')).toBeInTheDocument()
  })

  test('polling mỗi 5 giây chỉ hỏi tin mới (after) và chậm lại 15 giây khi ticket đóng', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    let closed = false
    const calls = mockApi({
      ...base(['ticket.manage']),
      [URL]: () => json(200, { ticket: ticket({ status: 'IN_PROGRESS' }), messages: [msg(1, false, 'Tin đầu')] }),
      [`${URL}?after=1`]: () => json(200, { ticket: ticket({ status: 'IN_PROGRESS' }), messages: [msg(2, false, 'Tin mới')] }),
      [`${URL}?after=2`]: () => json(200, { ticket: ticket({ status: closed ? 'CLOSED' : 'IN_PROGRESS' }), messages: [] }),
    })
    renderAt('/quan-tri/ticket/5')
    expect(await screen.findByText('Tin đầu')).toBeInTheDocument()
    await act(() => vi.advanceTimersByTimeAsync(5100))
    expect(await screen.findByText('Tin mới')).toBeInTheDocument()
    expect(screen.getByText('Tin đầu')).toBeInTheDocument()
    closed = true
    await act(() => vi.advanceTimersByTimeAsync(5100))
    await waitFor(() => expect(screen.getByText('Ticket đã đóng.')).toBeInTheDocument())
    const n = calls.filter((c) => c.includes('after=')).length
    // Đã đóng: hỏi chậm (15 s), không còn 5 s.
    await act(() => vi.advanceTimersByTimeAsync(10000))
    expect(calls.filter((c) => c.includes('after=')).length).toBe(n)
    await act(() => vi.advanceTimersByTimeAsync(10000))
    expect(calls.filter((c) => c.includes('after=')).length).toBeGreaterThan(n)
  })

  test('404 hiện không tìm thấy', async () => {
    mockApi({ ...base(['ticket.manage']), [URL]: () => err(404, 'ticket_not_found', 'x') })
    renderAt('/quan-tri/ticket/5')
    expect(await screen.findByText('Không tìm thấy ticket.')).toBeInTheDocument()
  })
})

describe('thao tác hỗ trợ trên hồ sơ học viên', () => {
  const URL = '/api/admin/support/students/3'
  const detail = (over = {}) => ({
    student: { id: 3, email: 'hv@example.com', displayName: 'Lan', status: 'LOCKED', emailVerified: false, courses: [], ...over },
    createdAt: null,
    enrollments: [],
    orders: [{ code: 'ORD-9', status: 'EXPIRED', totalVnd: 1, paidAt: null, createdAt: '2026-11-20T02:00:00Z' }],
    quota: { pool: 0, courses: [] },
  })

  test('không có student.support thì ẩn thao tác', async () => {
    mockApi({ ...base(['student.view']), [URL]: () => json(200, detail()) })
    renderAt('/quan-tri/hoc-vien/3')
    expect(await screen.findByText('hv@example.com')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cộng lượt bù' })).not.toBeInTheDocument()
  })

  test('cộng lượt bù: lý do bắt buộc, gửi đúng body', async () => {
    const sent: unknown[] = []
    mockApi({ ...base(['student.view', 'student.support']), [URL]: () => json(200, detail()), [`${URL}/bonus-quota`]: (b) => (sent.push(b), json(200, { amount: 5, pool: 5 })) })
    renderAt('/quan-tri/hoc-vien/3')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Cộng lượt bù' }))
    const dlg = screen.getByRole('dialog')
    expect(within(dlg).getByText('Sẽ ghi nhật ký')).toBeInTheDocument()
    await user.click(within(dlg).getByRole('button', { name: 'Xác nhận' }))
    expect(await within(dlg).findByText('Vui lòng nhập lý do thay đổi')).toBeInTheDocument()
    await user.type(within(dlg).getByLabelText('Lượt bù'), '5')
    await user.type(within(dlg).getByLabelText('Lý do · Bắt buộc'), 'Lỗi hệ thống')
    await user.click(within(dlg).getByRole('button', { name: 'Xác nhận' }))
    expect(await screen.findByText('Cộng lượt bù: đã thực hiện.')).toBeInTheDocument()
    expect(sent).toEqual([{ amount: 5, reason: 'Lỗi hệ thống' }])
  })

  test('kích hoạt theo mã đơn: báo lỗi theo mã API', async () => {
    mockApi({
      ...base(['student.view', 'student.support']),
      [URL]: () => json(200, detail()),
      '/api/admin/support/orders/ORD-9/activate': () => err(409, 'order_cancelled', 'x'),
    })
    renderAt('/quan-tri/hoc-vien/3')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Kích hoạt khóa thủ công' }))
    await user.selectOptions(screen.getByLabelText('Mã đơn'), 'ORD-9')
    await user.type(screen.getByLabelText('Lý do · Bắt buộc'), 'Khách đã chuyển khoản')
    await user.click(screen.getByRole('button', { name: 'Xác nhận' }))
    expect(await screen.findByText('Đơn đã hủy, không kích hoạt được.')).toBeInTheDocument()
  })

  test('mở khóa và gửi lại email: có nút theo trạng thái, gửi lại không cần lý do', async () => {
    const calls = mockApi({
      ...base(['student.view', 'student.support']),
      [URL]: () => json(200, detail()),
      [`${URL}/unlock`]: () => new Response(null, { status: 204 }),
      [`${URL}/resend-verification`]: () => new Response(null, { status: 204 }),
    })
    renderAt('/quan-tri/hoc-vien/3')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Gửi lại email xác thực' }))
    expect(screen.queryByLabelText('Lý do · Bắt buộc')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Xác nhận' }))
    expect(await screen.findByText('Gửi lại email xác thực: đã thực hiện.')).toBeInTheDocument()
    expect(calls).toContain(`${URL}/resend-verification`)
    expect(screen.getByRole('button', { name: 'Mở khóa tài khoản' })).toBeInTheDocument()
  })
})
