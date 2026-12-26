import { fireEvent, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { cls, detail } from './fixtures'
import type { ScheduleItem, Session } from './scheduleApi'
import { addDays, weekStart, ymd } from './scheduleFormat'

// Tester đợt #59/#60 (D-180, B6): xóa ghi chú, link không an toàn, ghi chú có HTML, góc nhìn học viên.
const now = new Date()
const at = (h: number, dayOffset = 0) => new Date(now.getFullYear(), now.getMonth(), now.getDate() + dayOffset, h).toISOString()
const week = () => `/api/me/schedule?from=${ymd(weekStart(now))}&to=${ymd(addDays(weekStart(now), 6))}`
const sess = (o: Partial<Session> = {}): Session => ({
  id: 1, classId: 3, kind: 'GROUP', studentId: null, mode: 'ONLINE', startsAt: at(9), endsAt: at(10), meetingUrl: 'https://meet.example/abc', taughtBy: 7, taughtByName: 'Cô Hoa',
  status: 'SCHEDULED', marked: false, myStatus: null, note: null, changed: false, previousStartsAt: null, previousEndsAt: null, ...o,
})
const item = (o: Partial<ScheduleItem> = {}): ScheduleItem => ({ ...sess(), className: 'Lớp A1', courseTitle: 'IELTS Foundation', ...o })
const base = { '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.teach'] }), '/api/teaching/classes': () => json(200, [cls]), '/api/classes/3': () => json(200, detail) }

beforeEach(() => setAccessToken('t'))
afterEach(() => vi.unstubAllGlobals())

test('điểm danh: xóa hết ghi chú cũ rồi lưu phải gửi chuỗi rỗng (null ở backend là giữ nguyên ghi chú)', async () => {
  let body: any
  const rows = [{ userId: 22, displayName: 'Nga', status: 'ABSENT', markedBy: 7, markedAt: at(-1), note: 'Ốm' }]
  mockApi({
    ...base,
    '/api/classes/3/sessions': () => json(200, [sess({ startsAt: at(-2), endsAt: at(-1), marked: true })]),
    '/api/classes/3/sessions/1/attendance': (b: any, i?: RequestInit) => (i?.method === 'PUT' ? ((body = b), json(200, rows)) : json(200, rows)),
  })
  const user = userEvent.setup()
  renderAt('/giang-day/lich/3/1/diem-danh')
  const note = await screen.findByLabelText('Ghi chú cho Nga')
  expect(note).toHaveValue('Ốm')
  await user.clear(note)
  await user.click(screen.getByRole('button', { name: 'Lưu điểm danh' }))
  await waitFor(() => expect(body).toBeDefined())
  expect(body.marks[0]).toEqual({ userId: 22, status: 'ABSENT', note: '' })
})

test('sửa buổi: xóa hết ghi chú buổi rồi lưu phải gửi chuỗi rỗng', async () => {
  let body: any
  mockApi({
    ...base,
    '/api/classes/3/sessions': () => json(200, [sess({ startsAt: at(9, 2), endsAt: at(10, 2), note: 'Mang sách' })]),
    '/api/classes/3/sessions/1': (b: any) => ((body = b), json(200, sess())),
  })
  const user = userEvent.setup()
  renderAt('/giang-day/lich/3/1/sua')
  const note = await screen.findByLabelText('Ghi chú')
  await waitFor(() => expect(note).toHaveValue('Mang sách'))
  fireEvent.change(note, { target: { value: '' } })
  await user.click(screen.getByRole('button', { name: 'Lưu buổi học' }))
  await waitFor(() => expect(body).toBeDefined())
  expect(body.note).toBe('')
})

test('lịch: link không phải http(s) không thành nút Vào lớp; ghi chú có HTML hiện dạng chữ; không có chữ AI', async () => {
  mockApi({
    ...base,
    [week()]: () => json(200, [
      item({ id: 1, meetingUrl: 'javascript:alert(1)', note: '<img src=x onerror=alert(1)>' }),
      item({ id: 2, startsAt: at(11), endsAt: at(12), meetingUrl: 'https://meet.example/ok' }),
    ]),
  })
  renderAt('/giang-day/lich')
  expect(await screen.findByText('Ghi chú: <img src=x onerror=alert(1)>')).toBeInTheDocument()
  expect(document.querySelector('img[src="x"]')).toBeNull()
  const links = screen.getAllByRole('link', { name: 'Vào lớp Lớp A1' })
  expect(links).toHaveLength(1)
  expect(links[0]).toHaveAttribute('href', 'https://meet.example/ok')
  expect(document.body.textContent ?? '').not.toMatch(/\bAI\b/)
})

test('học viên: lịch của tôi hiện trạng thái điểm danh của mình, không có nhãn nhân sự Đã điểm danh', async () => {
  mockApi({
    '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['learn.access'] }),
    [week()]: () => json(200, [item({ id: 1, startsAt: at(9), endsAt: at(10), marked: true, myStatus: 'LATE' })]),
  })
  renderAt('/lop-cua-toi/lich')
  expect(await screen.findByText(/Đi muộn/)).toBeInTheDocument()
  expect(screen.queryByText('Đã điểm danh')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: /Hủy|Sửa/ })).not.toBeInTheDocument()
})
