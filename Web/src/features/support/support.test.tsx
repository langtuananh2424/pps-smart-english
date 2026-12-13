import { act, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'

const info = { inHours: false, etaMessage: 'Phản hồi trong 24 giờ.', zaloUrl: 'https://zalo.me/x', hotline: '1900 1234' }
const t = (o = {}) => ({ id: 7, subject: 'Hỏi về hạn khóa', status: 'OPEN', assigned: false, lastMessageAt: '2026-11-30T03:00:00Z', createdAt: '2026-11-30T03:00:00Z', ...o })
const m = (id: number, fromStaff: boolean, body: string) => ({ id, fromStaff, body, createdAt: '2026-11-30T03:00:00Z' })
const base = { '/api/auth/refresh': () => json(200, auth), '/api/support/info': () => json(200, info) }

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('ngoài giờ hiện thẻ kèm thời gian phản hồi, Zalo và hotline; chưa có ticket thì hiện form', async () => {
  mockApi({ ...base, '/api/support/tickets': () => json(200, []) })
  renderAt('/tro-ly-cam')
  expect(await screen.findByText('Hỗ trợ ngoài giờ')).toBeInTheDocument()
  expect(screen.getByText(/Phản hồi trong 24 giờ/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Mở Zalo' })).toHaveAttribute('href', 'https://zalo.me/x')
  expect(screen.getByRole('link', { name: 'Gọi hotline' })).toHaveAttribute('href', 'tel:19001234')
  expect(await screen.findByLabelText('Tiêu đề')).toBeInTheDocument()
})

test('đã có ticket chưa đóng thì không hiện form', async () => {
  mockApi({ ...base, '/api/support/tickets': () => json(200, [t()]) })
  renderAt('/tro-ly-cam')
  expect(await screen.findByText('Bạn đang có một ticket chưa đóng')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Xem ticket' })).toHaveAttribute('href', '/ho-so/ticket/7')
  expect(screen.queryByLabelText('Tiêu đề')).not.toBeInTheDocument()
})

test('tạo ticket: kiểm tra trống rồi gửi và chuyển sang chi tiết', async () => {
  let posted: unknown
  mockApi({
    ...base,
    '/api/support/tickets': (body, init) => (init?.method === 'POST' ? ((posted = body), json(201, { ticket: t(), info })) : json(200, [])),
    '/api/support/tickets/7': () => json(200, { ticket: t(), messages: [m(1, false, 'Xin chào')] }),
  })
  renderAt('/tro-ly-cam')
  await userEvent.click(await screen.findByRole('button', { name: 'Gửi yêu cầu' }))
  expect(await screen.findByText('Vui lòng nhập tiêu đề')).toBeInTheDocument()
  await userEvent.type(screen.getByLabelText('Tiêu đề'), 'Hỏi về hạn khóa')
  await userEvent.type(screen.getByLabelText('Nội dung'), 'Xin chào')
  await userEvent.click(screen.getByRole('button', { name: 'Gửi yêu cầu' }))
  expect(await screen.findByRole('heading', { name: 'Hỏi về hạn khóa' })).toBeInTheDocument()
  expect(posted).toEqual({ subject: 'Hỏi về hạn khóa', message: 'Xin chào' })
})

test('đã có ticket chưa đóng (409) báo lỗi kèm link', async () => {
  mockApi({
    ...base,
    '/api/support/tickets': (_b, init) => (init?.method === 'POST' ? json(409, { error: { code: 'ticket_active', message: 'x', details: { ticketId: 9 } } }) : json(200, [])),
  })
  renderAt('/tro-ly-cam')
  await userEvent.type(await screen.findByLabelText('Tiêu đề'), 'a')
  await userEvent.type(screen.getByLabelText('Nội dung'), 'b')
  await userEvent.click(screen.getByRole('button', { name: 'Gửi yêu cầu' }))
  expect(await screen.findByRole('link', { name: 'Xem ticket' })).toHaveAttribute('href', '/ho-so/ticket/9')
})

test('danh sách ticket hiện nhãn D-128 (OPEN là Mới)', async () => {
  mockApi({ ...base, '/api/support/tickets': () => json(200, [t(), t({ id: 8, subject: 'Đã xong', status: 'CLOSED' }), t({ id: 9, subject: 'Đang làm', status: 'IN_PROGRESS' })]) })
  renderAt('/ho-so/ticket')
  expect(await screen.findByRole('link', { name: 'Hỏi về hạn khóa' })).toHaveAttribute('href', '/ho-so/ticket/7')
  expect(screen.getByText('Mới')).toBeInTheDocument()
  expect(screen.getByText('Đang xử lý')).toBeInTheDocument()
  expect(screen.getByText('Đã đóng')).toBeInTheDocument()
})

test('chat polling chỉ lấy tin mới bằng after và nối vào danh sách', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const urls: string[] = []
  mockApi({
    ...base,
    '/api/support/tickets/7': () => json(200, { ticket: t(), messages: [m(1, false, 'Xin chào')] }),
    '/api/support/tickets/7?after=1': () => json(200, { ticket: t({ status: 'IN_PROGRESS', assigned: true }), messages: [m(2, true, 'Mình đang kiểm tra')] }),
  }).push = (u) => urls.push(u)
  renderAt('/ho-so/ticket/7')
  expect(await screen.findByText('Xin chào')).toBeInTheDocument()
  await act(() => vi.advanceTimersByTimeAsync(5100))
  expect(await screen.findByText('Mình đang kiểm tra')).toBeInTheDocument()
  expect(screen.getByText('Xin chào')).toBeInTheDocument()
  expect(screen.getByText(/Đang xử lý/)).toBeInTheDocument()
  vi.useRealTimers()
})

test('gửi tin vào ticket đã đóng và đóng ticket', async () => {
  let sent: unknown
  let closedCalls = 0
  mockApi({
    ...base,
    '/api/support/tickets/7': () => json(200, { ticket: t({ status: 'CLOSED' }), messages: [m(1, false, 'Xin chào')] }),
    '/api/support/tickets/7/messages': (b) => ((sent = b), json(201, m(2, false, 'Cho hỏi thêm'))),
    '/api/support/tickets/7/close': () => (closedCalls++, json(200, t({ status: 'CLOSED' }))),
  })
  renderAt('/ho-so/ticket/7')
  expect(await screen.findByLabelText('Nhắn tiếp để mở lại ticket')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Đóng ticket' })).not.toBeInTheDocument()
  await userEvent.type(screen.getByLabelText('Nhắn tiếp để mở lại ticket'), 'Cho hỏi thêm')
  await userEvent.click(screen.getByRole('button', { name: 'Gửi tin nhắn' }))
  await waitFor(() => expect(sent).toEqual({ body: 'Cho hỏi thêm' }))
  expect(closedCalls).toBe(0)
})

test('đóng ticket đang mở', async () => {
  mockApi({
    ...base,
    '/api/support/tickets/7': () => json(200, { ticket: t(), messages: [m(1, false, 'Xin chào')] }),
    '/api/support/tickets/7/close': () => json(200, t({ status: 'CLOSED' })),
  })
  renderAt('/ho-so/ticket/7')
  await userEvent.click(await screen.findByRole('button', { name: 'Đóng ticket' }))
  expect(await screen.findByLabelText('Nhắn tiếp để mở lại ticket')).toBeInTheDocument()
})

test('ticket không phải của mình (404) báo không tìm thấy', async () => {
  mockApi({ ...base, '/api/support/tickets/7': () => apiError(404, 'Không tìm thấy ticket') })
  renderAt('/ho-so/ticket/7')
  expect(await screen.findByText(/Không tìm thấy ticket/)).toBeInTheDocument()
})

test('khách chưa đăng nhập thấy thẻ đăng nhập, Zalo và hotline do admin cài', async () => {
  mockApi({ '/api/support/contact': () => json(200, { ...info, etaMessage: 'Phản hồi trong 2 giờ.' }) })
  renderAt('/ho-tro')
  expect(await screen.findByRole('heading', { name: 'Đăng nhập để gặp nhân viên' })).toBeInTheDocument()
  expect(screen.getAllByRole('link', { name: 'Đăng nhập' }).map((a) => a.getAttribute('href'))).toContain('/dang-nhap?next=%2Ftro-ly-cam')
  expect(await screen.findByRole('link', { name: 'Mở Zalo' })).toHaveAttribute('href', 'https://zalo.me/x')
  expect(screen.getByRole('link', { name: 'Gọi hotline' })).toHaveAttribute('href', 'tel:19001234')
  expect(screen.getByText('Phản hồi trong 2 giờ.')).toBeInTheDocument()
})

test('khách: admin chưa cài Zalo/hotline thì mời đăng ký, không hiện nút chết', async () => {
  mockApi({ '/api/support/contact': () => json(200, { inHours: true, etaMessage: null, zaloUrl: null, hotline: null }) })
  renderAt('/ho-tro')
  expect(await screen.findByRole('link', { name: 'Đăng ký miễn phí' })).toHaveAttribute('href', '/dang-ky')
  expect(screen.queryByText('Mở Zalo')).not.toBeInTheDocument()
  expect(screen.queryByText('Gọi hotline')).not.toBeInTheDocument()
})

test('khách: link Zalo không phải https thì không thành link', async () => {
  mockApi({ '/api/support/contact': () => json(200, { inHours: true, etaMessage: null, zaloUrl: 'javascript:alert(1)', hotline: null }) })
  renderAt('/ho-tro')
  expect(await screen.findByRole('link', { name: 'Đăng nhập' })).toBeInTheDocument()
  await waitFor(() => expect(screen.queryByRole('link', { name: 'Mở Zalo' })).not.toBeInTheDocument())
})

test('khách: tải cách liên hệ lỗi thì có nút thử lại', async () => {
  let calls = 0
  mockApi({ '/api/support/contact': () => (++calls <= 2 ? apiError(500, 'Lỗi') : json(200, info)) })
  renderAt('/ho-tro')
  await userEvent.click(await screen.findByRole('button', { name: 'Thử lại' }, { timeout: 4000 }))
  expect(await screen.findByRole('link', { name: 'Mở Zalo' })).toBeInTheDocument()
})
  renderAt('/ho-tro')
  expect(await screen.findByRole('heading', { name: 'Đăng nhập để gặp nhân viên' })).toBeInTheDocument()
  expect(screen.getAllByRole('link', { name: 'Đăng nhập' }).map((a) => a.getAttribute('href'))).toContain('/dang-nhap?next=%2Ftro-ly-cam')
  expect(screen.getByRole('button', { name: 'Mở Zalo' })).toBeDisabled()
  expect(screen.getByRole('button', { name: 'Gọi hotline' })).toBeDisabled()
})
