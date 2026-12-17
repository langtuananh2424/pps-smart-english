import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { auth, json, mockApi, renderAt } from '../../../testUtils'

const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }) })
const SETTINGS = '/api/admin/support/settings'
const settings = (over = {}) => ({ timezone: 'Asia/Ho_Chi_Minh', etaMessage: 'Trong 1 ngày', zaloUrl: null, hotline: '1900 1234', hours: [{ dayOfWeek: 1, open: '08:00', close: '17:00' }], ...over })
const ticket = (over = {}) => ({ id: 5, subject: 'Hỏi hạn khóa', status: 'OPEN', studentId: 3, studentEmail: 'hv@example.com', studentName: 'Lan', assignedTo: null, assigneeName: null, lastMessageAt: null, createdAt: '2026-11-20T02:00:00Z', ...over })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('cài đặt hỗ trợ (D-128)', () => {
  test('quản trị sửa Zalo, hotline và giờ; gửi đúng body rồi báo đã lưu', async () => {
    const sent: unknown[] = []
    mockApi({
      ...base(['ticket.manage', 'support.configure']),
      [SETTINGS]: (b, init) => (init?.method === 'PUT' ? (sent.push(b), json(200, b)) : json(200, settings())),
    })
    renderAt('/quan-tri/ticket/cai-dat')
    const user = userEvent.setup()
    const zalo = await screen.findByLabelText('Link Zalo')
    await user.type(zalo, 'https://zalo.me/oa')
    await user.click(screen.getByRole('button', { name: 'Thêm khung giờ' }))
    expect(screen.getByLabelText('Ngày của khung 2')).toHaveValue('2') // thêm ngày kế tiếp
    await user.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
    expect(await screen.findByText('Đã lưu cài đặt hỗ trợ.')).toBeInTheDocument()
    expect(sent).toEqual([
      {
        timezone: 'Asia/Ho_Chi_Minh',
        etaMessage: 'Trong 1 ngày',
        zaloUrl: 'https://zalo.me/oa',
        hotline: '1900 1234',
        hours: [{ dayOfWeek: 1, open: '08:00', close: '17:00' }, { dayOfWeek: 2, open: '08:00', close: '17:00' }],
      },
    ])
  })

  test('chặn link Zalo không https, hotline có chữ, giờ đóng trước giờ mở và khung chồng nhau', async () => {
    const calls = mockApi({ ...base(['ticket.manage', 'support.configure']), [SETTINGS]: () => json(200, settings()) })
    renderAt('/quan-tri/ticket/cai-dat')
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('Link Zalo'), 'javascript:alert(1)')
    const hotline = screen.getByLabelText('Hotline')
    await user.clear(hotline)
    await user.type(hotline, 'gọi em')
    await user.click(screen.getByRole('button', { name: 'Thêm khung giờ' }))
    await user.selectOptions(screen.getByLabelText('Ngày của khung 2'), '1')
    fireEvent.change(screen.getByLabelText('Giờ mở khung 2'), { target: { value: '09:00' } }) // jsdom gõ từng ký tự vào ô time không ổn định
    await user.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
    expect(await screen.findByText('Link Zalo phải bắt đầu bằng https://')).toBeInTheDocument()
    expect(screen.getByText('Hotline chỉ gồm chữ số, dấu + ( ) . - và khoảng trắng')).toBeInTheDocument()
    expect(screen.getByText('Chồng với khung 08:00–17:00 cùng ngày')).toBeInTheDocument()
    expect(screen.getByLabelText('Link Zalo')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('Link Zalo')).toHaveAttribute('aria-describedby', expect.stringContaining('zaloUrl-err'))
    expect(calls.filter((c) => c === SETTINGS)).toHaveLength(1) // chỉ lần GET
  })

  test('lỗi field từ máy chủ gắn vào ô', async () => {
    mockApi({
      ...base(['ticket.manage', 'support.configure']),
      [SETTINGS]: (_b, init) =>
        init?.method === 'PUT' ? json(400, { error: { code: 'validation_failed', message: 'Dữ liệu không hợp lệ', details: { timezone: 'Cần múi giờ hợp lệ' } } }) : json(200, settings()),
    })
    renderAt('/quan-tri/ticket/cai-dat')
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Lưu cài đặt' }))
    expect(await screen.findByText('Cần múi giờ hợp lệ')).toBeInTheDocument()
  })

  test('nhân viên hỗ trợ chỉ xem: ô bị khóa, không có nút lưu', async () => {
    mockApi({ ...base(['ticket.manage']), [SETTINGS]: () => json(200, settings({ hours: [] })) })
    renderAt('/quan-tri/ticket/cai-dat')
    expect(await screen.findByText(/Bạn đang xem cài đặt/)).toBeInTheDocument()
    expect(screen.getByLabelText('Hotline')).toBeDisabled()
    expect(screen.getByText(/Chưa cài giờ/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Lưu cài đặt' })).not.toBeInTheDocument()
  })

  test('không có quyền ticket thì bị chặn', async () => {
    const calls = mockApi(base(['student.view']))
    renderAt('/quan-tri/ticket/cai-dat')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
    expect(calls).not.toContain(SETTINGS)
  })

  test('tải lỗi có nút thử lại', async () => {
    let n = 0
    mockApi({ ...base(['ticket.manage']), [SETTINGS]: () => (++n === 1 ? json(500, { error: { code: 'x', message: 'Lỗi' } }) : json(200, settings())) })
    renderAt('/quan-tri/ticket/cai-dat')
    await userEvent.setup().click(await screen.findByRole('button', { name: /Thử lại/ }))
    expect(await screen.findByLabelText('Hotline')).toHaveValue('1900 1234')
  })
})

describe('hộp thư: lọc người nhận (QT-SUP-01)', () => {
  const LIST = (q = '') => `/api/admin/support/tickets?${q}limit=20&page=1`
  test('lọc của tôi / chưa ai nhận, có cột người nhận và bỏ lọc', async () => {
    const calls = mockApi({
      ...base(['ticket.manage']),
      [LIST()]: () => json(200, { data: [ticket(), ticket({ id: 6, subject: 'Đổi email', status: 'IN_PROGRESS', assignedTo: 9, assigneeName: 'Chị Hoa' })], nextCursor: null }),
      [LIST('assignee=me&')]: () => json(200, { data: [], nextCursor: null }),
    })
    renderAt('/quan-tri/ticket')
    expect(await screen.findByText('Chị Hoa')).toBeInTheDocument()
    expect(screen.getAllByText('Chưa ai nhận').length).toBeGreaterThan(1) // ô của ticket chưa nhận và lựa chọn lọc
    expect(screen.getAllByText('Mới').length).toBeGreaterThan(0) // nhãn OPEN theo D-128
    const user = userEvent.setup()
    await user.selectOptions(screen.getByLabelText('Người nhận'), 'me')
    expect(await screen.findByText('Không có ticket khớp bộ lọc.')).toBeInTheDocument()
    expect(calls).toContain(LIST('assignee=me&'))
    await user.click(screen.getByRole('button', { name: 'Bỏ lọc' }))
    expect(await screen.findByText('Chị Hoa')).toBeInTheDocument()
    // nút ở đầu trang và tab của nhóm Vận hành
    for (const a of screen.getAllByRole('link', { name: 'Cài đặt hỗ trợ' })) expect(a).toHaveAttribute('href', '/quan-tri/ticket/cai-dat')
  })
})

describe('khối ticket trên hồ sơ học viên (QT-STU-02)', () => {
  const URL = '/api/admin/support/students/3'
  const detail = { student: { id: 3, email: 'hv@example.com', displayName: 'Lan', status: 'ACTIVE', emailVerified: true, courses: [] }, createdAt: null, enrollments: [], orders: [], quota: { pool: 0, courses: [] } }

  test('có ticket.manage: thấy ticket, số đang mở và link sang ticket', async () => {
    mockApi({
      ...base(['student.view', 'ticket.manage']),
      [URL]: () => json(200, detail),
      [`${URL}/tickets`]: () => json(200, [ticket(), ticket({ id: 4, subject: 'Lỗi video', status: 'CLOSED', assignedTo: 9, assigneeName: 'Chị Hoa' })]),
    })
    renderAt('/quan-tri/hoc-vien/3')
    const card = (await screen.findByRole('heading', { name: 'Ticket hỗ trợ · 1 đang mở' })).closest('section')!
    expect(within(card).getByRole('link', { name: /Hỏi hạn khóa/ })).toHaveAttribute('href', '/quan-tri/ticket/5')
    expect(within(card).getByText('Chị Hoa')).toBeInTheDocument()
    expect(within(card).getByText('Đã đóng')).toBeInTheDocument()
  })

  test('chưa có ticket thì báo rỗng', async () => {
    mockApi({ ...base(['student.view', 'ticket.manage']), [URL]: () => json(200, detail), [`${URL}/tickets`]: () => json(200, []) })
    renderAt('/quan-tri/hoc-vien/3')
    expect(await screen.findByText('Học viên chưa gửi yêu cầu hỗ trợ nào.')).toBeInTheDocument()
  })

  test('không có ticket.manage: không gọi API ticket, không hiện khối', async () => {
    const calls = mockApi({ ...base(['student.view']), [URL]: () => json(200, detail) })
    renderAt('/quan-tri/hoc-vien/3')
    expect(await screen.findByText('hv@example.com')).toBeInTheDocument()
    await waitFor(() => expect(calls).toContain('/api/me/permissions'))
    expect(screen.queryByText(/Ticket hỗ trợ/)).not.toBeInTheDocument()
    expect(calls).not.toContain(`${URL}/tickets`)
  })
})
