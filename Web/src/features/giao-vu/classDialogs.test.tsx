import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// #194: thao tác trang chi tiết lớp mở thành hộp thoại, trạng thái nằm trong ?mo=.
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
  '/api/admin/classes/staff-candidates?role=ASSISTANT': () => json(200, [{ userId: 9, displayName: 'Cô Mai', email: 'mai@x.vn' }]),
})
const search = (r: ReturnType<typeof renderAt>) => r.state.location.search

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test.each([
  ['Sửa', 'Sửa lớp', '?mo=sua'],
  ['Kèm 1-1', 'Tạo buổi kèm 1-1', '?mo=kem'],
  ['Phân công', 'Phân công', '?mo=phan-cong'],
])('nút %s mở hộp thoại, đặt ?mo, Back đóng', async (button, title, param) => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  const r = renderAt('/giao-vu/lop/5')
  await userEvent.click(await screen.findByRole('button', { name: button }))
  expect(await screen.findByRole('dialog', { name: title })).toBeInTheDocument()
  expect(search(r)).toBe(param)
  await act(() => r.navigate(-1))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(search(r)).toBe('')
})

test('menu Lịch sử mở hộp thoại ?mo=lich-su&hv, hiện các dòng, nút × đóng', async () => {
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, detail()),
    '/api/admin/classes/students/20/history': () => json(200, [{ classId: 5, className: 'Lớp A1', status: 'ACTIVE', joinedAt: '2026-11-21T03:00:00Z', leftAt: null, joinedByName: 'Giáo vụ Mai' }]),
  })
  const r = renderAt('/giao-vu/lop/5')
  await userEvent.click(await screen.findByRole('button', { name: 'Thao tác Bé Lan' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Lịch sử' }))
  const dlg = await screen.findByRole('dialog', { name: 'Lịch sử xếp lớp' })
  expect(search(r)).toBe('?mo=lich-su&hv=20')
  expect(await within(dlg).findByText(/Người xếp vào: Giáo vụ Mai/)).toBeInTheDocument()
  await userEvent.click(within(dlg).getByRole('button', { name: 'Đóng hộp thoại' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
})

test.each([
  ['/giao-vu/lop/5/sua', '?mo=sua', 'Sửa lớp'],
  ['/giao-vu/lop/5/phan-cong', '?mo=phan-cong', 'Phân công'],
  ['/giao-vu/lop/5/kem', '?mo=kem', 'Tạo buổi kèm 1-1'],
  ['/giao-vu/lop/5/hoc-vien/20/lich-su', '?mo=lich-su&hv=20', 'Lịch sử xếp lớp'],
])('đường dẫn cũ %s chuyển sang chi tiết lớp và mở hộp thoại', async (path, param, title) => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()), '/api/admin/classes/students/20/history': () => json(200, []) })
  const r = renderAt(path)
  expect(await screen.findByRole('dialog', { name: title })).toBeInTheDocument()
  expect(r.state.location.pathname).toBe('/giao-vu/lop/5')
  expect(search(r)).toBe(param)
})

test('đường dẫn cũ vẫn chịu chốt quyền class.manage', async () => {
  const calls = mockApi({ ...base(['class.teach']), '/api/classes/5': () => json(200, detail()) })
  renderAt('/giao-vu/lop/5/sua')
  expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  expect(calls.some((c) => c.startsWith('/api/classes/5'))).toBe(false)
})

test('sửa lớp thành công: gửi PATCH, đóng hộp thoại, chi tiết tải lại', async () => {
  let name = 'Lớp A1'
  const patches: string[] = []
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, detail({ name })),
    '/api/admin/classes/5': (b, init) => {
      patches.push(`${init?.method} ${JSON.stringify(b)}`)
      name = 'Lớp A1 mới'
      return json(200, cls({ name }))
    },
  })
  const r = renderAt('/giao-vu/lop/5?mo=sua')
  const input = await screen.findByLabelText('Tên lớp')
  await userEvent.clear(input)
  await userEvent.type(input, 'Lớp A1 mới')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu lớp' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(patches).toHaveLength(1)
  expect(patches[0]).toContain('PATCH')
  expect(search(r)).toBe('')
  expect(await screen.findByRole('heading', { name: 'Lớp A1 mới' })).toBeInTheDocument()
})

test('đóng khi form đã sửa: hỏi xác nhận trong hộp thoại, Không giữ nguyên, Bỏ thay đổi đóng', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  const confirm = vi.spyOn(window, 'confirm')
  renderAt('/giao-vu/lop/5?mo=sua')
  await userEvent.type(await screen.findByLabelText('Tên lớp'), ' x')
  await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
  const ask = await screen.findByRole('alertdialog', { name: 'Bỏ thông tin vừa nhập?' })
  await userEvent.click(within(ask).getByRole('button', { name: 'Không' }))
  expect(screen.getByRole('dialog', { name: 'Sửa lớp' })).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
  await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Bỏ thay đổi' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(confirm).not.toHaveBeenCalled()
})

test('đóng form chưa sửa: đóng ngay, không hỏi', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  renderAt('/giao-vu/lop/5?mo=kem')
  await userEvent.click(await screen.findByRole('button', { name: 'Hủy' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
})

test('kèm 1-1 thành công: đóng hộp thoại và báo trên trang chi tiết', async () => {
  const bodies: unknown[] = []
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, detail()),
    '/api/admin/classes/5/tutoring': (b) => {
      bodies.push(b)
      return json(201, {})
    },
  })
  renderAt('/giao-vu/lop/5?mo=kem')
  await screen.findByRole('option', { name: 'Bé Lan' })
  await userEvent.selectOptions(screen.getByLabelText('Học viên'), '20')
  await userEvent.selectOptions(screen.getByLabelText('Trợ giảng'), '8')
  await userEvent.type(screen.getByLabelText('Ngày'), '2026-12-02')
  await userEvent.type(screen.getByLabelText('Giờ bắt đầu'), '09:00')
  await userEvent.type(screen.getByLabelText('Giờ kết thúc'), '10:00')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu buổi kèm' }))
  expect(await screen.findByRole('status')).toHaveTextContent('Đã tạo buổi kèm 1-1')
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument()) // đóng qua điều hướng router (bất đồng bộ), sau khi báo
  expect(bodies).toHaveLength(1)
})

test('kèm 1-1 trùng giờ: hộp thoại vẫn mở và hiện buổi trùng', async () => {
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, detail()),
    '/api/admin/classes/5/tutoring': () =>
      json(409, { error: { code: 'session_overlap', message: 'Trùng giờ với buổi khác', details: { className: 'Lớp B2', startsAt: '2026-12-02T02:00:00Z', endsAt: '2026-12-02T03:00:00Z' } } }),
  })
  renderAt('/giao-vu/lop/5?mo=kem')
  await screen.findByRole('option', { name: 'Bé Lan' })
  await userEvent.selectOptions(screen.getByLabelText('Học viên'), '20')
  await userEvent.selectOptions(screen.getByLabelText('Trợ giảng'), '8')
  await userEvent.type(screen.getByLabelText('Ngày'), '2026-12-02')
  await userEvent.type(screen.getByLabelText('Giờ bắt đầu'), '09:00')
  await userEvent.type(screen.getByLabelText('Giờ kết thúc'), '10:00')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu buổi kèm' }))
  const dlg = screen.getByRole('dialog', { name: 'Tạo buổi kèm 1-1' })
  expect(await within(dlg).findByText(/Trùng với buổi của lớp Lớp B2/)).toBeInTheDocument()
})

test('phân công: thêm trợ giảng xong thẻ Người dạy cập nhật, hộp thoại vẫn mở', async () => {
  let added = false
  mockApi({
    ...base(),
    '/api/classes/5': () => {
      const d = detail()
      if (added) d.staff.push({ id: 3, userId: 9, displayName: 'Cô Mai', role: 'ASSISTANT', assignedFrom: '2026-12-01', assignedTo: null, active: true })
      return json(200, d)
    },
    '/api/admin/classes/5/assistants': () => {
      added = true
      return json(201, {})
    },
  })
  renderAt('/giao-vu/lop/5?mo=phan-cong')
  const dlg = await screen.findByRole('dialog', { name: 'Phân công' })
  await within(dlg).findByRole('option', { name: /Cô Mai/ })
  await userEvent.selectOptions(within(dlg).getByLabelText('Trợ giảng'), '9')
  await userEvent.click(within(dlg).getByRole('button', { name: 'Thêm trợ giảng' }))
  await waitFor(() => expect(screen.getAllByText('Cô Mai').length).toBeGreaterThan(1)) // thẻ nền + bảng trong hộp thoại
  expect(screen.getByRole('dialog', { name: 'Phân công' })).toBeInTheDocument()
  await userEvent.click(within(dlg).getByRole('button', { name: 'Đóng' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
})
