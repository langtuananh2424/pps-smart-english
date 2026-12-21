import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const row = (o = {}) => ({
  userId: 7,
  displayName: 'Cô Hoa',
  username: 'hoa.gv',
  roles: ['TEACHER', 'ASSISTANT'],
  classes: [
    { classId: 5, name: 'Lớp A1', role: 'TEACHER' },
    { classId: 6, name: 'Lớp B2', role: 'ASSISTANT' },
  ],
  sessionsThisWeek: 3,
  weeklySlots: [
    { dayOfWeek: 2, start: '19:00', end: '20:30' },
    { dayOfWeek: 4, start: '19:00', end: '20:30' },
  ],
  ...o,
})
const base = { '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.manage'] }) }
const page = (data: unknown[]) => json(200, { data, nextCursor: null, total: data.length })
const ROSTER = '/api/admin/classes/teachers?limit=20&page=1'

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('hiện người dạy với lớp, số buổi, khung giờ; không còn nút Phân công', async () => {
  mockApi({ ...base, [ROSTER]: () => page([row(), row({ userId: 8, displayName: 'Thầy Nam', username: 'nam.tg', roles: ['ASSISTANT'], classes: [], sessionsThisWeek: 0, weeklySlots: [] })]) })
  renderAt('/giao-vu/giao-vien')
  const table = await screen.findByRole('table', { name: 'Người dạy' })
  expect(within(table).getByText('Cô Hoa')).toBeInTheDocument()
  expect(within(table).getByText('hoa.gv · Giáo viên, Trợ giảng')).toBeInTheDocument()
  expect(within(table).getByText('Lớp A1 (chính)')).toBeInTheDocument()
  expect(within(table).getByText('Lớp B2 (trợ giảng)')).toBeInTheDocument()
  expect(within(table).getByText('T3, T5 · 19:00–20:30')).toBeInTheDocument()
  expect(within(table).getByText('Chưa phụ trách lớp nào')).toBeInTheDocument()
  expect(within(table).getByText('Chưa có lịch')).toBeInTheDocument()
  expect(within(table).getByText('3')).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: /Phân công/ })).not.toBeInTheDocument()
  expect(screen.queryByText('Phân công')).not.toBeInTheDocument()
})

test('bấm một người mở lịch học lọc theo người đó', async () => {
  mockApi({ ...base, [ROSTER]: () => page([row()]) })
  renderAt('/giao-vu/giao-vien')
  const link = await screen.findByRole('link', { name: /Cô Hoa/ })
  expect(link).toHaveAttribute('href', '/giao-vu/lich?gv=7')
  expect(link).toHaveAttribute('title', 'Xem lịch dạy')
})

test('lọc vai trò ghi lên URL và gửi lên API; tìm theo tên gửi q', async () => {
  const calls = mockApi({ ...base, [ROSTER]: () => page([row()]), '/api/admin/classes/teachers?role=ASSISTANT&limit=20&page=1': () => page([]), '/api/admin/classes/teachers?q=hoa&limit=20&page=1': () => page([row()]) })
  const r = renderAt('/giao-vu/giao-vien')
  await screen.findByRole('table', { name: 'Người dạy' })
  await userEvent.selectOptions(screen.getByLabelText('Vai trò'), 'ASSISTANT')
  expect(r.state.location.search).toBe('?role=ASSISTANT')
  expect(await screen.findByText('Không tìm thấy người dạy nào.')).toBeInTheDocument()
  expect(calls).toContain('/api/admin/classes/teachers?role=ASSISTANT&limit=20&page=1')
  await userEvent.selectOptions(screen.getByLabelText('Vai trò'), '')
  await userEvent.type(screen.getByLabelText('Tên người dạy'), 'hoa')
  expect(await screen.findByText('Cô Hoa')).toBeInTheDocument()
  await vi.waitFor(() => expect(r.state.location.search).toBe('?q=hoa'))
})

test('chưa có ai: hiện trạng thái trống; lỗi: có nút thử lại', { timeout: 15000 }, async () => {
  let fail = true
  mockApi({ ...base, [ROSTER]: () => (fail ? json(500, { error: { code: 'X', message: 'Lỗi máy chủ' } }) : page([])) })
  renderAt('/giao-vu/giao-vien')
  const retry = await screen.findByRole('button', { name: 'Thử lại' }, { timeout: 8000 })
  fail = false
  await userEvent.click(retry)
  expect(await screen.findByText('Chưa có giáo viên hay trợ giảng nào')).toBeInTheDocument()
})

test('role sai trên URL bị bỏ, không gửi lên API', async () => {
  const calls = mockApi({ ...base, [ROSTER]: () => page([row()]) })
  const r = renderAt('/giao-vu/giao-vien?role=BOGUS')
  await screen.findByRole('table', { name: 'Người dạy' })
  expect(r.state.location.search).toBe('')
  expect(calls.some((c) => c.includes('BOGUS'))).toBe(false)
})

test('lịch mở từ danh sách giáo viên: người chưa có buổi trong tuần vẫn hiện tên ở ô lọc', async () => {
  mockApi({
    ...base,
    '/api/admin/classes?status=OPEN&limit=100': () => json(200, { data: [], nextCursor: null }),
    '/api/admin/classes/staff-candidates?role=TEACHER': () => json(200, [{ userId: 7, displayName: 'Cô Hoa', email: 'hoa@x.vn' }]),
    '/api/admin/classes/staff-candidates?role=ASSISTANT': () => json(200, []),
  })
  const f = globalThis.fetch
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => (url.startsWith('/api/admin/classes/schedule?') ? json(200, []) : f(url, init)))
  renderAt('/giao-vu/lich?gv=7')
  expect(await screen.findByRole('option', { name: 'Cô Hoa' })).toBeInTheDocument()
  expect(screen.getByLabelText('Giáo viên')).toHaveValue('7')
})
