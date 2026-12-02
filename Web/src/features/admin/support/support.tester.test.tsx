import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'

// Tester đợt hỗ trợ (#30 G1, #22 G2).
const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }) })
const XSS = '<img src=x onerror="window.__xss=1"><script>window.__xss=2</script>'
const ticket = (over = {}) => ({ id: 5, subject: 'Tra cứu', status: 'IN_PROGRESS', studentId: 3, studentEmail: 'hv@example.com', studentName: 'Lan', assignedTo: 9, lastMessageAt: null, createdAt: '2026-11-20T02:00:00Z', ...over })
const msg = (id: number, fromStaff: boolean, body: string) => ({ id, fromStaff, body, createdAt: '2026-11-20T02:00:00Z' })
const range = (from: number, to: number) => Array.from({ length: to - from + 1 }, (_, i) => msg(from + i, i % 2 === 0, 'tin ' + (from + i)))
const URL = '/api/admin/support/tickets/5'

beforeEach(() => setAccessToken(null))
afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

test('nhân viên: tiêu đề, tên học viên, tin nhắn có HTML hiển thị dạng chữ', async () => {
  mockApi({
    ...base(['ticket.manage']),
    '/api/admin/support/tickets?limit=20': () => json(200, { data: [ticket({ subject: XSS, studentName: XSS })], nextCursor: null }),
    [URL]: () => json(200, { ticket: ticket({ subject: XSS, studentName: XSS }), messages: [msg(1, false, XSS)] }),
  })
  const router = renderAt('/quan-tri/ticket')
  expect(await screen.findAllByText(XSS, { exact: false, selector: 'span' })).toHaveLength(2)
  await act(() => router.navigate('/quan-tri/ticket/5'))
  await screen.findByText('Thông tin học viên')
  // tiêu đề (#5 · ...), tin nhắn, tên học viên ở thẻ thông tin: đều là chữ
  expect(screen.getByRole('heading', { name: '#5 · ' + XSS })).toBeInTheDocument()
  expect(screen.getAllByText(XSS).length).toBeGreaterThanOrEqual(2)
  expect(document.querySelector('img[src="x"]')).toBeNull()
  expect((window as unknown as { __xss?: number }).__xss).toBeUndefined()
})

test('có ticket.manage nhưng không có student.view: không gọi hồ sơ học viên, không hiện link hồ sơ', async () => {
  const calls = mockApi({ ...base(['ticket.manage']), [URL]: () => json(200, { ticket: ticket(), messages: [] }) })
  renderAt('/quan-tri/ticket/5')
  expect(await screen.findByText('Thông tin học viên')).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Xem hồ sơ' })).not.toBeInTheDocument()
  expect(calls.some((c) => c.includes('/admin/support/students/'))).toBe(false)
})

test('menu quản trị chỉ hiện mục Ticket khi có ticket.manage', async () => {
  mockApi({ ...base(['student.view', 'learn.access']), '/api/admin/support/students?q=': () => json(200, []) })
  renderAt('/quan-tri/hoc-vien')
  await screen.findAllByText('Học viên')
  expect(screen.queryByRole('link', { name: /^Ticket$/ })).not.toBeInTheDocument()
})

test('ticket đã đóng có hơn 100 tin vẫn hiện tin cuối cùng (nhân viên)', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  mockApi({
    ...base(['ticket.manage']),
    [URL]: () => json(200, { ticket: ticket({ status: 'CLOSED' }), messages: range(1, 100) }),
    [`${URL}?after=100`]: () => json(200, { ticket: ticket({ status: 'CLOSED' }), messages: range(101, 130) }),
  })
  renderAt('/quan-tri/ticket/5')
  // Tải tiếp ngay trong cùng lần tải đầu, không chờ chu kỳ polling (15 s khi đóng).
  expect(await screen.findByText('tin 130')).toBeInTheDocument()
  expect(screen.getAllByText(/^tin \d+$/)).toHaveLength(130)
})

test('trả lời chỉ khoảng trắng hoặc quá 2000 ký tự bị chặn ở form', async () => {
  const calls = mockApi({ ...base(['ticket.manage']), [URL]: () => json(200, { ticket: ticket(), messages: [] }) })
  renderAt('/quan-tri/ticket/5')
  const user = userEvent.setup()
  await user.type(await screen.findByLabelText('Soạn tin nhắn'), '   ')
  await user.click(screen.getByRole('button', { name: 'Gửi phản hồi' }))
  expect(await screen.findByText('Vui lòng nhập nội dung')).toBeInTheDocument()
  await user.clear(screen.getByLabelText('Soạn tin nhắn'))
  await user.click(screen.getByLabelText('Soạn tin nhắn'))
  await user.paste('a'.repeat(2001))
  await user.click(screen.getByRole('button', { name: 'Gửi phản hồi' }))
  expect(await screen.findByText('Tối đa 2000 ký tự')).toBeInTheDocument()
  expect(calls.some((c) => c.endsWith('/messages'))).toBe(false)
})

// Chrome mới: Element.scrollIntoView trả về Promise. useEffect(() => end.current?.scrollIntoView?.(...)) trả Promise đó làm hàm dọn dẹp,
// nên khi số tin đổi React gọi destroy() và trang sập ("destroy is not a function"). Tái hiện trên Chrome thật khi nhân viên gửi trả lời.
test('gửi trả lời khi scrollIntoView trả Promise (Chrome) không làm sập trang', async () => {
  const orig = Element.prototype.scrollIntoView
  Element.prototype.scrollIntoView = function () {
    return Promise.resolve() as unknown as void
  }
  try {
    mockApi({
      ...base(['ticket.manage']),
      [URL]: () => json(200, { ticket: ticket(), messages: [msg(1, false, 'Tin đầu')] }),
      [`${URL}/messages`]: () => json(201, msg(2, true, 'Đã nhận')),
      [`${URL}?after=1`]: () => json(200, { ticket: ticket(), messages: [msg(2, true, 'Đã nhận')] }),
    })
    renderAt('/quan-tri/ticket/5')
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('Soạn tin nhắn'), 'Đã nhận')
    await user.click(screen.getByRole('button', { name: 'Gửi phản hồi' }))
    expect(await screen.findByText('Đã nhận', { selector: 'p' })).toBeInTheDocument()
    expect(screen.getByText('Tin đầu')).toBeInTheDocument()
  } finally {
    Element.prototype.scrollIntoView = orig
  }
})

// Ticket đóng thì trang nhân viên ngừng polling; học viên nhắn tiếp (mở lại) thì nhân viên đang mở trang không thấy gì tới khi tải lại.
test('nhân viên đang xem ticket đã đóng vẫn thấy học viên mở lại', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  let reopened = false
  mockApi({
    ...base(['ticket.manage']),
    [URL]: () => json(200, { ticket: ticket({ status: 'CLOSED' }), messages: [msg(1, false, 'Tin đầu')] }),
    [`${URL}?after=1`]: () => json(200, { ticket: ticket({ status: reopened ? 'OPEN' : 'CLOSED' }), messages: reopened ? [msg(2, false, 'Em hỏi thêm')] : [] }),
  })
  renderAt('/quan-tri/ticket/5')
  expect(await screen.findByText('Ticket đã đóng.')).toBeInTheDocument()
  reopened = true
  // Ticket đóng vẫn hỏi lại mỗi 15 s: trong ~16 s phải thấy tin mở lại và form trả lời.
  await act(() => vi.advanceTimersByTimeAsync(16_000))
  expect(screen.getByText('Em hỏi thêm')).toBeInTheDocument()
  expect(screen.getByLabelText('Soạn tin nhắn')).toBeInTheDocument()
})

// Trả lời của nhân viên được nối thẳng vào cache rồi poll tiếp với after = id tin vừa gửi.
// Học viên nhắn (id nhỏ hơn) trong khoảng giữa hai lần poll thì tin đó bị bỏ qua vĩnh viễn tới khi tải lại trang.
test('nhân viên trả lời đúng lúc học viên vừa nhắn: tin của học viên không bị mất', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  let sent = false
  mockApi({
    ...base(['ticket.manage']),
    [URL]: () => json(200, { ticket: ticket(), messages: [msg(1, false, 'Tin đầu')] }),
    [`${URL}?after=1`]: () => json(200, { ticket: ticket(), messages: sent ? [msg(2, false, 'HV nhắn chen'), msg(3, true, 'NV trả lời')] : [] }),
    [`${URL}?after=2`]: () => json(200, { ticket: ticket(), messages: [msg(3, true, 'NV trả lời')] }),
    [`${URL}?after=3`]: () => json(200, { ticket: ticket(), messages: [] }),
    [`${URL}/messages`]: () => ((sent = true), json(201, msg(3, true, 'NV trả lời'))),
  })
  renderAt('/quan-tri/ticket/5')
  const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
  await user.type(await screen.findByLabelText('Soạn tin nhắn'), 'NV trả lời')
  await user.click(screen.getByRole('button', { name: 'Gửi phản hồi' }))
  expect(await screen.findByText('NV trả lời', { selector: 'p' })).toBeInTheDocument()
  await act(() => vi.advanceTimersByTimeAsync(11_000))
  expect(screen.getByText('HV nhắn chen')).toBeInTheDocument()
})

describe('G2 thao tác hỗ trợ: dữ liệu biên ở form', () => {
  const SURL = '/api/admin/support/students/3'
  const detail = { student: { id: 3, email: 'hv@example.com', displayName: 'Lan', status: 'ACTIVE', emailVerified: true, courses: [] }, createdAt: null, enrollments: [], orders: [{ code: 'ORD-P', status: 'PAID', totalVnd: 1, paidAt: null, createdAt: '2026-11-20T02:00:00Z' }], quota: { pool: 0, courses: [] } }

  test.each(['0', '501', '-1', '1.5', 'abc', '1e2'])('lượt bù %s bị chặn, không gọi API', async (amt) => {
    const calls = mockApi({ ...base(['student.view', 'student.support']), [SURL]: () => json(200, detail) })
    renderAt('/quan-tri/hoc-vien/3')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Cộng lượt bù' }))
    const dlg = screen.getByRole('dialog')
    await user.type(within(dlg).getByLabelText('Lượt bù'), amt)
    await user.type(within(dlg).getByLabelText('Lý do · Bắt buộc'), 'bù')
    await user.click(within(dlg).getByRole('button', { name: 'Xác nhận' }))
    expect(await within(dlg).findByRole('alert')).toBeInTheDocument()
    expect(calls.some((c) => c.endsWith('/bonus-quota'))).toBe(false)
  })

  test('lý do chỉ khoảng trắng bị chặn; chỉ còn 2 thao tác; đơn đã thanh toán không chọn được, không có đơn chờ thì tắt nút kích hoạt', async () => {
    const calls = mockApi({ ...base(['student.view', 'student.support']), [SURL]: () => json(200, detail) })
    renderAt('/quan-tri/hoc-vien/3')
    const user = userEvent.setup()
    expect(await screen.findByRole('button', { name: 'Kích hoạt khóa thủ công' })).toBeDisabled()
    expect(screen.getByText('Học viên chưa có đơn chờ thanh toán.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mở khóa tài khoản' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Gửi lại email xác thực' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cộng lượt bù' }))
    const dlg = screen.getByRole('dialog')
    await user.type(within(dlg).getByLabelText('Lượt bù'), '1')
    await user.type(within(dlg).getByLabelText('Lý do · Bắt buộc'), '    ')
    await user.click(within(dlg).getByRole('button', { name: 'Xác nhận' }))
    expect(await within(dlg).findByText('Vui lòng nhập lý do thay đổi')).toBeInTheDocument()
    expect(calls.some((c) => c.includes('/bonus-quota'))).toBe(false)
  })

  test('mã đơn có ký tự đặc biệt được mã hóa trong URL', async () => {
    const withOdd = { ...detail, orders: [{ ...detail.orders[0], code: '../x?y', status: 'PENDING' }] }
    const calls = mockApi({ ...base(['student.view', 'student.support']), [SURL]: () => json(200, withOdd) })
    renderAt('/quan-tri/hoc-vien/3')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Kích hoạt khóa thủ công' }))
    const dlg = screen.getByRole('dialog')
    await user.selectOptions(within(dlg).getByLabelText('Mã đơn'), '../x?y')
    await user.type(within(dlg).getByLabelText('Lý do · Bắt buộc'), 'r')
    await user.click(within(dlg).getByRole('button', { name: 'Xác nhận' }))
    await waitFor(() => expect(calls).toContain('/api/admin/support/orders/..%2Fx%3Fy/activate'))
  })

  // Cách chặn mới: không có ô nhập tự do, chỉ chọn trong đơn chưa thanh toán của chính học viên, nên không thể gửi mã đơn của người khác.
  test('mã đơn của học viên khác không chọn được: chỉ liệt kê đơn chưa thanh toán của học viên đang xem', async () => {
    const two = { ...detail, orders: [{ ...detail.orders[0], code: 'ORD-P', status: 'PAID' }, { ...detail.orders[0], code: 'ORD-W', status: 'PENDING' }] }
    mockApi({ ...base(['student.view', 'student.support']), [SURL]: () => json(200, two) })
    renderAt('/quan-tri/hoc-vien/3')
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Kích hoạt khóa thủ công' }))
    const dlg = screen.getByRole('dialog')
    expect(within(dlg).queryByRole('textbox', { name: 'Mã đơn' })).not.toBeInTheDocument()
    expect(within(dlg).getAllByRole('option').map((o) => o.textContent)).toEqual(['Chọn đơn chưa thanh toán', 'ORD-W'])
  })

  // Backend chỉ từ chối đơn đã hủy (và đã thanh toán); đơn hết hạn vẫn kích hoạt được.
  test('danh sách đơn: bỏ PAID và CANCELLED, giữ PENDING và EXPIRED; chưa chọn đơn thì không gọi API', async () => {
    const o = detail.orders[0]
    const four = { ...detail, orders: [{ ...o, code: 'ORD-P', status: 'PAID' }, { ...o, code: 'ORD-C', status: 'CANCELLED' }, { ...o, code: 'ORD-E', status: 'EXPIRED' }, { ...o, code: 'ORD-W', status: 'PENDING' }] }
    const calls = mockApi({ ...base(['student.view', 'student.support']), [SURL]: () => json(200, four) })
    renderAt('/quan-tri/hoc-vien/3')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Kích hoạt khóa thủ công' }))
    const dlg = screen.getByRole('dialog')
    expect(within(dlg).getAllByRole('option').map((x) => x.getAttribute('value'))).toEqual(['', 'ORD-E', 'ORD-W'])
    await user.type(within(dlg).getByLabelText('Lý do · Bắt buộc'), 'r')
    await user.click(within(dlg).getByRole('button', { name: 'Xác nhận' }))
    expect(await within(dlg).findByText('Vui lòng chọn đơn')).toBeInTheDocument()
    expect(calls.some((c) => c.includes('/activate'))).toBe(false)
  })

  test('chỉ có đơn đã hủy: nút kích hoạt bị tắt', async () => {
    const onlyCancelled = { ...detail, orders: [{ ...detail.orders[0], code: 'ORD-C', status: 'CANCELLED' }] }
    mockApi({ ...base(['student.view', 'student.support']), [SURL]: () => json(200, onlyCancelled) })
    renderAt('/quan-tri/hoc-vien/3')
    expect(await screen.findByRole('button', { name: 'Kích hoạt khóa thủ công' })).toBeDisabled()
  })
})
