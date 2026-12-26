import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// #122 (D-194): thao tác chuyển vào menu ⋯ phải giữ đúng điều kiện cũ (FR-CLS-02/03).
const cls = (o = {}) => ({ id: 5, courseId: 3, courseTitle: 'IELTS Foundation', name: 'Lớp A1', startsOn: '2026-12-01', endsOn: '2027-02-01', mode: 'ONLINE', capacity: 25, status: 'OPEN', activeMembers: 18, teacher: { userId: 7, displayName: 'Cô Hoa' }, ...o })
const detail = (o = {}) => ({
  info: cls(o),
  staff: [
    { id: 1, userId: 7, displayName: 'Cô Hoa', role: 'TEACHER', assignedFrom: '2026-11-01', assignedTo: null, active: true },
    { id: 2, userId: 8, displayName: 'Thầy Nam', role: 'ASSISTANT', assignedFrom: '2026-11-01', assignedTo: null, active: true },
  ],
  members: [{ userId: 20, displayName: 'Bé Lan', email: 'lan@x.vn', status: 'ACTIVE' }],
})
const base = (perms: string[] = ['class.manage']) => ({
  '/api/auth/refresh': () => json(200, auth),
  '/api/me/permissions': () => json(200, { permissions: perms }),
  '/api/admin/classes/courses': () => json(200, []),
  '/api/admin/classes/staff-candidates?role=TEACHER': () => json(200, []),
  '/api/admin/classes/staff-candidates?role=ASSISTANT': () => json(200, []),
})

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('phân công lớp mở: chỉ dòng trợ giảng có menu Thu hồi, giáo viên chính không có', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  renderAt('/giao-vu/lop/5?mo=phan-cong')
  const table = await screen.findByRole('table', { name: 'Đang phụ trách' })
  expect(within(table).queryByRole('button', { name: 'Thao tác Cô Hoa' })).not.toBeInTheDocument()
  await userEvent.click(within(table).getByRole('button', { name: 'Thao tác Thầy Nam' }))
  expect(screen.getAllByRole('menuitem').map((m) => m.textContent)).toEqual(['Thu hồi'])
})

test('phân công lớp đã đóng: không có menu Thu hồi, không có form đổi người', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail({ status: 'CLOSED' })) })
  renderAt('/giao-vu/lop/5?mo=phan-cong')
  const table = await screen.findByRole('table', { name: 'Đang phụ trách' })
  expect(within(table).queryByRole('button', { name: /^Thao tác/ })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Lưu phân công' })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Thêm trợ giảng' })).not.toBeInTheDocument()
})

test('chi tiết lớp đã đóng: menu học viên chỉ còn Lịch sử, không chuyển/rút', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail({ status: 'CLOSED' })) })
  renderAt('/giao-vu/lop/5')
  await userEvent.click(await screen.findByRole('button', { name: 'Thao tác Bé Lan' }))
  const items = screen.getAllByRole('menuitem')
  expect(items.map((m) => m.textContent)).toEqual(['Lịch sử'])
  await userEvent.click(items[0])
  expect(await screen.findByRole('dialog', { name: 'Lịch sử xếp lớp' })).toBeInTheDocument()
})

test('thiếu class.manage: vào trang phân công bị chặn, không lộ menu thao tác', async () => {
  const calls = mockApi({ ...base(['class.teach']), '/api/classes/5': () => json(200, detail()) })
  renderAt('/giao-vu/lop/5?mo=phan-cong')
  expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: /^Thao tác/ })).not.toBeInTheDocument()
  expect(calls.some((c) => c.startsWith('/api/admin/classes/5'))).toBe(false)
})
