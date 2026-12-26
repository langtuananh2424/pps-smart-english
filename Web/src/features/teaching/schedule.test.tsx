import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { cls, detail } from './fixtures'
import type { ScheduleItem, Session } from './scheduleApi'
import { addDays, weekStart, ymd } from './scheduleFormat'

const now = new Date()
const at = (h: number, dayOffset = 0) => new Date(now.getFullYear(), now.getMonth(), now.getDate() + dayOffset, h).toISOString()
const week = () => `/api/me/schedule?from=${ymd(weekStart(now))}&to=${ymd(addDays(weekStart(now), 6))}`
const sess = (o: Partial<Session> = {}): Session => ({
  id: 1, classId: 3, kind: 'GROUP', studentId: null, mode: 'ONLINE', startsAt: at(9), endsAt: at(10), meetingUrl: 'https://meet.example/abc', taughtBy: 7, taughtByName: 'Cô Hoa',
  status: 'SCHEDULED', marked: false, myStatus: null, note: null, changed: false, previousStartsAt: null, previousEndsAt: null, ...o,
})
const item = (o: Partial<ScheduleItem> = {}): ScheduleItem => ({ ...sess(), className: 'Lớp A1', courseTitle: 'IELTS Foundation', ...o })
const err = (status: number, code: string, message: string, details?: unknown) => json(status, { error: { code, message, details } })
const base = { '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.teach'], roles: ['TEACHER'] }), '/api/teaching/classes': () => json(200, [cls]), '/api/classes/3': () => json(200, detail) }

beforeEach(() => setAccessToken('t'))
afterEach(() => vi.unstubAllGlobals())

describe('lịch dạy', () => {
  test('hiện nhãn Đã đổi kèm giờ cũ, Đã hủy, Đã điểm danh và link Vào lớp; lọc theo lớp', async () => {
    mockApi({
      ...base,
      [week()]: () => json(200, [
        item({ id: 1, changed: true, previousStartsAt: at(8), previousEndsAt: at(9) }),
        item({ id: 2, status: 'CANCELLED', startsAt: at(11), endsAt: at(12) }),
        item({ id: 3, marked: true, startsAt: at(13), endsAt: at(14), classId: 4, className: 'Lớp B2' }),
      ]),
    })
    renderAt('/giang-day/lich')
    expect(await screen.findByText('Đã đổi')).toBeInTheDocument()
    expect(screen.getByText(/Giờ cũ/)).toBeInTheDocument()
    expect(screen.getByText('Đã hủy')).toBeInTheDocument()
    expect(screen.getByText('Đã điểm danh')).toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: 'Vào lớp Lớp A1' })).toHaveLength(1) // buổi hủy không có link
    await userEvent.selectOptions(screen.getByLabelText('Lớp'), '3')
    expect(screen.queryByText(/Lớp B2/)).not.toBeInTheDocument()
    expect(document.body.textContent).not.toMatch(/\bAI\b/)
  })

  test('buổi đã điểm danh khóa Sửa và Hủy, có giải thích', async () => {
    mockApi({ ...base, [week()]: () => json(200, [item({ marked: true })]) })
    renderAt('/giang-day/lich')
    expect(await screen.findByText(/không đổi giờ hoặc hủy được/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Hủy buổi' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Sửa' })).not.toBeInTheDocument()
  })

  test('hủy buổi: hỏi xác nhận rồi gọi cancel', async () => {
    const calls = mockApi({ ...base, [week()]: () => json(200, [item()]), '/api/classes/3/sessions/1/cancel': () => json(200, sess({ status: 'CANCELLED' })) })
    const user = userEvent.setup()
    renderAt('/giang-day/lich')
    await user.click(await screen.findByRole('button', { name: 'Hủy buổi' }))
    await user.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Hủy buổi' }))
    await waitFor(() => expect(calls).toContain('/api/classes/3/sessions/1/cancel'))
  })
})

describe('tạo buổi', () => {
  const fill = (link?: string) => {
    fireEvent.change(screen.getByLabelText('Ngày học'), { target: { value: '2099-01-05' } })
    fireEvent.change(screen.getByLabelText('Giờ bắt đầu'), { target: { value: '09:00' } })
    fireEvent.change(screen.getByLabelText('Giờ kết thúc'), { target: { value: '10:30' } })
    if (link) fireEvent.change(screen.getByLabelText('Link học trực tuyến'), { target: { value: link } })
  }

  test('online bắt buộc link; không gửi khi thiếu', async () => {
    const calls = mockApi({ ...base })
    const user = userEvent.setup()
    renderAt('/giang-day/lich/tao?lop=3')
    await screen.findByRole('option', { name: 'Lớp A1' })
    fill()
    await user.click(screen.getByRole('button', { name: 'Lưu buổi học' }))
    expect(await screen.findByText('Buổi online cần link học')).toBeInTheDocument()
    expect(calls.some((c) => c.endsWith('/sessions'))).toBe(false)
  })

  test('409 session_overlap nêu buổi trùng; lưu thành công gửi lặp hằng tuần và ghi chú', async () => {
    let body: any
    let first = true
    mockApi({
      ...base,
      '/api/classes/3/sessions': (b) => {
        body = b
        return first ? ((first = false), err(409, 'session_overlap', 'Trùng giờ với buổi khác.', { conflictSessionId: 9, className: 'Lớp B2', startsAt: at(9), endsAt: at(10) })) : json(201, [sess()])
      },
    })
    const user = userEvent.setup()
    renderAt('/giang-day/lich/tao?lop=3')
    await screen.findByRole('option', { name: 'Lớp A1' })
    fill('https://meet.example/x')
    await user.click(screen.getByLabelText('Lặp hằng tuần đến ngày'))
    fireEvent.change(screen.getByLabelText('Lặp đến hết ngày'), { target: { value: '2099-02-05' } })
    fireEvent.change(screen.getByLabelText('Ghi chú'), { target: { value: 'Ôn tập' } })
    await user.click(screen.getByRole('button', { name: 'Lưu buổi học' }))
    expect(await screen.findByText(/Buổi trùng: lớp Lớp B2/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Lưu buổi học' }))
    await waitFor(() => expect(screen.queryByText(/Buổi trùng/)).not.toBeInTheDocument())
    expect(body).toMatchObject({ mode: 'ONLINE', meetingUrl: 'https://meet.example/x', repeatUntil: '2099-02-05', note: 'Ôn tập' })
  })

  test('lỗi validation của backend hiện dưới ô', async () => {
    mockApi({ ...base, '/api/classes/3/sessions': () => err(400, 'validation_failed', 'Dữ liệu không hợp lệ', { meetingUrl: 'Link tối đa 500 ký tự' }) })
    const user = userEvent.setup()
    renderAt('/giang-day/lich/tao?lop=3')
    await screen.findByRole('option', { name: 'Lớp A1' })
    fill('https://x.vn')
    await user.click(screen.getByRole('button', { name: 'Lưu buổi học' }))
    expect(await screen.findByText('Link tối đa 500 ký tự')).toBeInTheDocument()
  })
})

describe('điểm danh', () => {
  const rows = [
    { userId: 21, displayName: 'Minh', status: null, markedBy: null, markedAt: null },
    { userId: 22, displayName: 'Nga', status: 'ABSENT', markedBy: 7, markedAt: at(10) },
  ]
  const att = (s: Session, extra = {}) => ({
    ...base,
    '/api/classes/3/sessions': () => json(200, [s]),
    '/api/classes/3/sessions/1/attendance': (b: unknown, i?: RequestInit) => (i?.method === 'PUT' ? json(200, rows) : json(200, rows)),
    ...extra,
  })

  test('buổi chưa diễn ra: báo Chưa đến giờ và không cho lưu', async () => {
    mockApi(att(sess({ startsAt: at(9, 3), endsAt: at(10, 3) })))
    renderAt('/giang-day/lich/3/1/diem-danh')
    expect(await screen.findByText(/Chưa đến giờ/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Lưu điểm danh' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Đánh dấu tất cả có mặt' })).toBeDisabled()
  })

  test('tất cả có mặt, đổi một người, ghi chú, lưu gửi đủ marks', async () => {
    let body: any
    mockApi(att(sess({ startsAt: at(-2), endsAt: at(-1) }), { '/api/classes/3/sessions/1/attendance': (b: any, i?: RequestInit) => (i?.method === 'PUT' ? ((body = b), json(200, rows)) : json(200, rows)) }))
    const user = userEvent.setup()
    renderAt('/giang-day/lich/3/1/diem-danh')
    await user.click(await screen.findByRole('button', { name: 'Đánh dấu tất cả có mặt' }))
    await user.click(screen.getByRole('radio', { name: 'Nga: Đi muộn' }))
    await user.type(screen.getByLabelText('Ghi chú cho Nga'), 'Kẹt xe')
    expect(screen.getByText('2/2 học viên đã chọn trạng thái')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Lưu điểm danh' }))
    await waitFor(() => expect(body).toBeDefined())
    expect(body.marks).toEqual([{ userId: 21, status: 'PRESENT' }, { userId: 22, status: 'LATE', note: 'Kẹt xe' }])
    expect(await screen.findByText('Đã lưu điểm danh.')).toBeInTheDocument()
  })

  test('409 session_not_started từ máy chủ hiện thông điệp', async () => {
    mockApi(att(sess({ startsAt: at(-2), endsAt: at(-1) }), { '/api/classes/3/sessions/1/attendance': (b: unknown, i?: RequestInit) => (i?.method === 'PUT' ? err(409, 'session_not_started', 'Buổi học chưa diễn ra, chưa điểm danh được') : json(200, rows)) }))
    const user = userEvent.setup()
    renderAt('/giang-day/lich/3/1/diem-danh')
    await user.click(await screen.findByRole('radio', { name: 'Minh: Có mặt' }))
    await user.click(screen.getByRole('button', { name: 'Lưu điểm danh' }))
    expect(await screen.findByText('Buổi học chưa diễn ra, chưa điểm danh được')).toBeInTheDocument()
  })

  test('lịch sử sửa: người sửa, cũ → mới, ghi chú', async () => {
    mockApi(att(sess({ startsAt: at(-2), endsAt: at(-1), marked: true }), {
      '/api/classes/3/sessions/1/attendance/history': () => json(200, [{ userId: 22, oldStatus: 'ABSENT', newStatus: 'EXCUSED', oldNote: null, newNote: 'Có giấy', changedBy: 7, changedByName: 'Cô Hoa', changedAt: at(11) }]),
    }))
    const user = userEvent.setup()
    renderAt('/giang-day/lich/3/1/diem-danh')
    await user.click(await screen.findByRole('button', { name: 'Lịch sử sửa' }))
    expect(await screen.findByText(/Vắng → Vắng có phép/)).toBeInTheDocument()
    expect(screen.getByText(/Cô Hoa/)).toBeInTheDocument()
    expect(screen.getByText(/— → Có giấy/)).toBeInTheDocument()
  })
})
