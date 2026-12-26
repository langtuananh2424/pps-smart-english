import { screen } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { cls, detail } from '../teaching/fixtures'
import { addDays, weekStart, ymd } from '../teaching/scheduleFormat'

const now = new Date()
const at = (h: number, d = 0) => new Date(now.getFullYear(), now.getMonth(), now.getDate() + d, h).toISOString()
const myClass = { ...cls, teacher: { userId: 7, displayName: 'Cô Hoa' } }
const range = `from=${ymd(now)}&to=${ymd(addDays(now, 13))}`
const week = `from=${ymd(weekStart(now))}&to=${ymd(addDays(weekStart(now), 6))}`
const item = (o = {}) => ({
  id: 1, classId: 3, kind: 'GROUP', studentId: null, mode: 'ONLINE', startsAt: at(9, 1), endsAt: at(10, 1), meetingUrl: 'https://meet.example/a', taughtBy: 7, taughtByName: 'Cô Hoa',
  status: 'SCHEDULED', marked: false, myStatus: null, note: null, changed: false, previousStartsAt: null, previousEndsAt: null, className: 'Lớp A1', courseTitle: 'IELTS Foundation', ...o,
})
const base = {
  '/api/auth/refresh': () => json(200, auth),
  '/api/me/permissions': () => json(200, { permissions: ['learn.access'] }),
  '/api/me/classes': () => json(200, [myClass]),
  '/api/me/classes/waiting': () => json(200, []),
  '/api/classes/3': () => json(200, { ...detail, members: null, staff: [{ userId: 7, displayName: 'Cô Hoa', role: 'TEACHER', active: true }, { userId: 8, displayName: 'Thầy Bình', role: 'ASSISTANT', active: true }] }),
  '/api/classes/3/attendance/me': () => json(200, { present: 4, late: 1, absent: 1, excused: 0, marked: 6, ratePercent: 83 }),
  [`/api/me/schedule?${range}`]: () => json(200, [item()]),
}

beforeEach(() => setAccessToken('t'))
afterEach(() => vi.unstubAllGlobals())

test('có lớp: thông tin lớp, buổi kế tiếp và chuyên cần', async () => {
  mockApi(base)
  renderAt('/lop-cua-toi')
  expect(await screen.findByText('Thầy Bình')).toBeInTheDocument()
  expect(screen.getByText('Cô Hoa')).toBeInTheDocument()
  expect(await screen.findByText('83%')).toBeInTheDocument()
  expect(screen.getByText('4 buổi')).toBeInTheDocument()
  expect(await screen.findByText(/Buổi nhóm · Trực tuyến/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Xem bài được giao' })).toHaveAttribute('href', '/bai-giao')
  expect(document.body.textContent).not.toMatch(/\bAI\b/)
})

test('chuyên cần chưa có mẫu (ratePercent null) hiện —', async () => {
  mockApi({ ...base, '/api/classes/3/attendance/me': () => json(200, { present: 0, late: 0, absent: 0, excused: 0, marked: 0, ratePercent: null }) })
  renderAt('/lop-cua-toi')
  expect(await screen.findByText('Tỷ lệ có mặt')).toBeInTheDocument()
  expect(await screen.findAllByText('0 buổi')).toHaveLength(4)
  expect(screen.getByText('Tỷ lệ có mặt').nextSibling).toHaveTextContent('—')
})

test('chờ xếp lớp: thẻ thông báo, khóa, ngày mua và lối vào phần tự học', async () => {
  mockApi({ ...base, '/api/me/classes': () => json(200, []), '/api/me/classes/waiting': () => json(200, [{ courseId: 9, courseTitle: 'IELTS Foundation', purchasedAt: '2026-11-20T03:00:00Z' }]) })
  renderAt('/lop-cua-toi')
  expect(await screen.findByText('Bạn đang chờ xếp lớp')).toBeInTheDocument()
  expect(screen.getByText(/Khóa: IELTS Foundation/)).toBeInTheDocument()
  expect(screen.getByText(/Ngày mua: 20\/11\/2026/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Học phần tự học' })).toBeInTheDocument()
  expect(screen.queryByText('Bạn chưa có lớp')).not.toBeInTheDocument()
})

test('không có lớp và không chờ: trạng thái rỗng dẫn tới khóa học', async () => {
  mockApi({ ...base, '/api/me/classes': () => json(200, []) })
  renderAt('/lop-cua-toi')
  expect(await screen.findByRole('link', { name: 'Xem khóa học' })).toHaveAttribute('href', '/khoa-hoc')
})

test('lịch buổi học: nhãn Đã đổi, Đã hủy, trạng thái điểm danh của tôi, Vào lớp', async () => {
  mockApi({
    ...base,
    [`/api/me/schedule?${week}`]: () => json(200, [
      item({ id: 1, startsAt: at(9), endsAt: at(10), changed: true, previousStartsAt: at(8), previousEndsAt: at(9) }),
      item({ id: 2, startsAt: at(11), endsAt: at(12), status: 'CANCELLED' }),
      item({ id: 3, startsAt: at(0), endsAt: at(1), myStatus: 'LATE', mode: 'OFFLINE', meetingUrl: null }),
    ]),
  })
  renderAt('/lop-cua-toi/lich')
  expect(await screen.findByText('Đã đổi')).toBeInTheDocument()
  expect(screen.getByText('Đã hủy')).toBeInTheDocument()
  expect(screen.getByText(/Đi muộn/)).toBeInTheDocument()
  expect(screen.getAllByRole('link', { name: 'Vào lớp Lớp A1' })).toHaveLength(1)
})

test('trang Khóa học: có lớp thì hiện lối vào Lớp của tôi, khách không gọi API', async () => {
  const calls = mockApi({ ...base, '/api/courses': () => json(200, []) })
  renderAt('/khoa-hoc')
  expect(await screen.findByRole('link', { name: /Lớp của tôi/ })).toHaveAttribute('href', '/lop-cua-toi')
  expect(calls).toContain('/api/me/classes')
})

test('nav: Lớp của tôi nằm dưới Khóa học; không có class.manage thì không có nút đổi sang Giáo vụ', async () => {
  mockApi({ ...base })
  renderAt('/lop-cua-toi')
  await screen.findByText('Cô Hoa')
  expect(screen.getByRole('link', { name: /Khóa học/ })).toHaveClass('bg-brand-soft')
  expect(screen.queryByRole('link', { name: /Đổi sang giao diện/ })).not.toBeInTheDocument()
})

test('nav: có class.manage thì thấy Giáo vụ', async () => {
  mockApi({ ...base, '/api/me/permissions': () => json(200, { permissions: ['learn.access', 'class.manage'] }) })
  renderAt('/lop-cua-toi')
  expect(await screen.findByRole('link', { name: /Giáo vụ/ })).toHaveAttribute('href', '/giao-vu')
})
