import { act, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Tester đợt hỗ trợ (#30 FR-SUP-02, phía học viên).
const XSS = '<img src=x onerror="window.__xss=1"><script>window.__xss=2</script>'
const info = { inHours: true, etaMessage: null, zaloUrl: null, hotline: null }
const t = (o = {}) => ({ id: 7, subject: 'Hỏi', status: 'OPEN', assigned: false, lastMessageAt: '2026-11-30T03:00:00Z', createdAt: '2026-11-30T03:00:00Z', ...o })
const m = (id: number, fromStaff: boolean, body: string) => ({ id, fromStaff, body, createdAt: '2026-11-30T03:00:00Z' })
const base = { '/api/auth/refresh': () => json(200, auth), '/api/support/info': () => json(200, info) }
const range = (from: number, to: number) => Array.from({ length: to - from + 1 }, (_, i) => m(from + i, i % 2 === 0, 'tin ' + (from + i)))

beforeEach(() => setAccessToken(null))
afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

test('nội dung tin nhắn và tiêu đề có HTML hiển thị dạng chữ, không tạo thẻ img/script', async () => {
  mockApi({ ...base, '/api/support/tickets/7': () => json(200, { ticket: t({ subject: XSS }), messages: [m(1, false, XSS), m(2, true, XSS)] }) })
  renderAt('/ho-so/ticket/7')
  expect(await screen.findByRole('heading', { name: XSS })).toBeInTheDocument()
  expect(screen.getAllByText(XSS)).toHaveLength(3)
  expect(document.querySelector('img[src="x"]')).toBeNull()
  expect(document.querySelector('main script, [role="log"] script')).toBeNull()
  expect((window as unknown as { __xss?: number }).__xss).toBeUndefined()
})

test('tin chỉ có khoảng trắng bị chặn ở form, không gọi API', async () => {
  const calls = mockApi({ ...base, '/api/support/tickets/7': () => json(200, { ticket: t(), messages: [m(1, false, 'a')] }) })
  renderAt('/ho-so/ticket/7')
  await userEvent.type(await screen.findByLabelText('Nhập tin nhắn'), '    ')
  await userEvent.click(screen.getByRole('button', { name: 'Gửi tin nhắn' }))
  expect(await screen.findByText('Vui lòng nhập tin nhắn')).toBeInTheDocument()
  expect(calls.some((c) => c.endsWith('/messages'))).toBe(false)
  expect(screen.getByLabelText('Nhập tin nhắn')).toHaveAttribute('maxLength', '2000')
})

// Backend trả tối đa 100 tin mỗi lần (TicketMessenger.PAGE). Ticket đã đóng ngừng polling nên phần sau tin 100 không bao giờ được tải.
test('ticket đã đóng có hơn 100 tin vẫn hiện tin cuối cùng', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  mockApi({
    ...base,
    '/api/support/tickets/7': () => json(200, { ticket: t({ status: 'CLOSED' }), messages: range(1, 100) }),
    '/api/support/tickets/7?after=100': () => json(200, { ticket: t({ status: 'CLOSED' }), messages: range(101, 130) }),
  })
  renderAt('/ho-so/ticket/7')
  // Tải tiếp ngay trong lần tải đầu (ticket đóng không còn polling).
  expect(await screen.findByText('tin 130')).toBeInTheDocument()
  expect(screen.getAllByText(/^tin \d+$/)).toHaveLength(130)
})

test('ticket đang mở có hơn 100 tin: các lần hỏi sau nối tiếp đủ tin, không trùng', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  mockApi({
    ...base,
    '/api/support/tickets/7': () => json(200, { ticket: t(), messages: range(1, 100) }),
    '/api/support/tickets/7?after=100': () => json(200, { ticket: t(), messages: range(100, 130) }),
    '/api/support/tickets/7?after=130': () => json(200, { ticket: t(), messages: [] }),
  })
  renderAt('/ho-so/ticket/7')
  expect(await screen.findByText('tin 100')).toBeInTheDocument()
  await act(() => vi.advanceTimersByTimeAsync(5100))
  expect(await screen.findByText('tin 130')).toBeInTheDocument()
  expect(screen.getAllByText('tin 100')).toHaveLength(1)
  expect(screen.getAllByRole('listitem').filter((li) => li.closest('[role="log"]'))).toHaveLength(130)
})

test('nhắn vào ticket đã đóng (mở lại) thì polling chạy lại để thấy trả lời của nhân viên', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  let reopened = false
  mockApi({
    ...base,
    '/api/support/tickets/7': () => json(200, { ticket: t({ status: 'CLOSED' }), messages: [m(1, false, 'a')] }),
    '/api/support/tickets/7/messages': () => ((reopened = true), json(201, m(2, false, 'mở lại'))),
    '/api/support/tickets/7?after=1': () => json(200, { ticket: t({ status: reopened ? 'OPEN' : 'CLOSED' }), messages: reopened ? [m(2, false, 'mở lại')] : [] }),
    '/api/support/tickets/7?after=2': () => json(200, { ticket: t({ status: 'IN_PROGRESS', assigned: true }), messages: [m(3, true, 'NV trả lời')] }),
  })
  renderAt('/ho-so/ticket/7')
  await userEvent.type(await screen.findByLabelText('Nhắn tiếp để mở lại ticket'), 'mở lại')
  await userEvent.click(screen.getByRole('button', { name: 'Gửi tin nhắn' }))
  expect(await screen.findByText('mở lại')).toBeInTheDocument()
  await act(() => vi.advanceTimersByTimeAsync(5100))
  expect(await screen.findByText('NV trả lời')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Đóng ticket' })).toBeInTheDocument()
})

test('khách vào /ho-so/ticket bị chuyển đi, không gọi API ticket', async () => {
  const calls = mockApi({})
  const router = renderAt('/ho-so/ticket/7')
  await waitFor(() => expect(router.state.location.pathname).not.toBe('/ho-so/ticket/7'))
  expect(calls.some((c) => c.startsWith('/api/support/tickets'))).toBe(false)
})
