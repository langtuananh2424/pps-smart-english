import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Tester #196 (FR-CLS-09, D-245): XSS qua tên, lọc từ URL, phân trang, a11y bảng, và điểm ghép với Lịch học (?gv=).
const row = (o = {}) => ({
  userId: 7,
  displayName: 'Cô Hoa',
  username: 'hoa.gv',
  roles: ['TEACHER'],
  classes: [{ classId: 5, name: 'Lớp A1', role: 'TEACHER' }],
  sessionsThisWeek: 1,
  weeklySlots: [],
  ...o,
})
const base = { '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.manage'] }) }
const page = (data: unknown[], total = data.length) => json(200, { data, nextCursor: null, total })
const ROSTER = '/api/admin/classes/teachers?limit=20&page=1'

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('tên người dạy, tên lớp chứa HTML hiện thành chữ, không chèn phần tử', async () => {
  const evil = '<img src=x onerror="window.__xss=1">'
  mockApi({ ...base, [ROSTER]: () => page([row({ displayName: evil, username: '<b>u</b>', classes: [{ classId: 5, name: '<script>alert(1)</script>', role: 'ASSISTANT' }] })]) })
  renderAt('/giao-vu/giao-vien')
  const table = await screen.findByRole('table', { name: 'Người dạy' })
  expect(within(table).getByText(evil)).toBeInTheDocument()
  expect(within(table).getByText('<script>alert(1)</script> (trợ giảng)')).toBeInTheDocument()
  expect(table.querySelector('img, script, b')).toBeNull()
  expect((window as unknown as { __xss?: number }).__xss).toBeUndefined()
})

test('mở trang từ URL có q, role, trang: gửi đúng lên API và điền lại bộ lọc', async () => {
  const url = '/api/admin/classes/teachers?q=hoa&role=TEACHER&limit=20&page=2'
  const calls = mockApi({ ...base, [url]: () => page([row()], 25) })
  renderAt('/giao-vu/giao-vien?q=hoa&role=TEACHER&trang=2')
  await screen.findByRole('table', { name: 'Người dạy' })
  expect(calls).toContain(url)
  expect(screen.getByLabelText('Tên người dạy')).toHaveValue('hoa')
  expect(screen.getByLabelText('Vai trò')).toHaveValue('TEACHER')
  expect(screen.getByRole('button', { name: 'Trang 2' })).toHaveAttribute('aria-current', 'page')
})

test('sang trang 2 ghi trang lên URL và gọi page=2', async () => {
  const p2 = '/api/admin/classes/teachers?limit=20&page=2'
  const calls = mockApi({ ...base, [ROSTER]: () => page([row()], 25), [p2]: () => page([row({ userId: 9, displayName: 'Thầy Bình' })], 25) })
  const r = renderAt('/giao-vu/giao-vien')
  await screen.findByText('Cô Hoa')
  await userEvent.click(screen.getByRole('button', { name: 'Trang 2' }))
  expect(await screen.findByText('Thầy Bình')).toBeInTheDocument()
  expect(calls).toContain(p2)
  expect(r.state.location.search).toBe('?trang=2')
})

test('bảng có tiêu đề cột; link người dạy dùng bàn phím được', async () => {
  mockApi({ ...base, [ROSTER]: () => page([row()]) })
  renderAt('/giao-vu/giao-vien')
  const table = await screen.findByRole('table', { name: 'Người dạy' })
  const headers = within(table).getAllByRole('columnheader').map((h) => h.textContent)
  expect(headers).toEqual(expect.arrayContaining(['Người dạy', 'Lớp đang phụ trách', 'Buổi tuần này', 'Khung giờ dạy']))
  const link = within(table).getByRole('link', { name: /Cô Hoa/ })
  link.focus()
  expect(link).toHaveFocus()
})

// Điểm ghép TeachersPage -> SchedulePage: lọc theo gv làm ở máy khách trên dữ liệu tuần (API lịch không nhận gv).
const day = new Date()
const iso = (h: number) => new Date(day.getFullYear(), day.getMonth(), day.getDate(), h).toISOString()
const item = (o = {}) => ({ id: 1, classId: 5, className: 'Lớp A1', courseTitle: 'IELTS', kind: 'GROUP', mode: 'ONLINE', startsAt: iso(9), endsAt: iso(10), meetingUrl: null, taughtBy: 7, taughtByName: 'Cô Hoa', status: 'SCHEDULED', marked: false, ...o })

function stubSchedule(items: unknown[]) {
  const scheduleCalls: string[] = []
  const f = globalThis.fetch
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    if (url.startsWith('/api/admin/classes/schedule?')) {
      scheduleCalls.push(url)
      return json(200, items)
    }
    return f(url, init)
  })
  return scheduleCalls
}

test('bấm một người ở danh sách mở Lịch học chỉ hiện buổi của người đó', async () => {
  mockApi({ ...base, [ROSTER]: () => page([row()]), '/api/admin/classes?status=OPEN&limit=100': () => page([]) })
  const scheduleCalls = stubSchedule([item(), item({ id: 2, classId: 6, className: 'Lớp B2', taughtBy: 8, taughtByName: 'Thầy Nam', startsAt: iso(14), endsAt: iso(15) })])
  const r = renderAt('/giao-vu/giao-vien')
  await userEvent.click(await screen.findByRole('link', { name: /Cô Hoa/ }))
  await waitFor(() => expect(r.state.location.pathname).toBe('/giao-vu/lich'))
  expect(r.state.location.search).toContain('gv=7')
  expect(await screen.findByRole('link', { name: 'Lớp A1' })).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Lớp B2' })).not.toBeInTheDocument()
  expect(screen.getByLabelText('Giáo viên')).toHaveValue('7')
  expect(scheduleCalls.length).toBeGreaterThan(0)
})

test('Lịch học ?gv= của người không có buổi tuần này: báo trống, không hiện buổi người khác', async () => {
  mockApi({ ...base, '/api/admin/classes?status=OPEN&limit=100': () => page([]) })
  stubSchedule([item({ taughtBy: 8, taughtByName: 'Thầy Nam' })])
  const r = renderAt('/giao-vu/lich?gv=7')
  expect(await screen.findByText('Giáo viên này chưa có buổi nào trong tuần.')).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Lớp A1' })).not.toBeInTheDocument()
  expect(r.state.location.search).toContain('gv=7')
})
