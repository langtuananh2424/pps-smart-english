import { QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { AuthProvider } from '../../auth/AuthContext'
import { setAccessToken } from '../../lib/api'
import { makeQueryClient } from '../../lib/queryClient'
import { routes } from '../../routes'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Tester #194: bàn phím (Esc, Tab, focus), tham số URL sai, lớp đã đóng, nút Back khi mở bằng link trực tiếp, XSS.
const cls = (o = {}) => ({ id: 5, courseId: 3, courseTitle: 'IELTS Foundation', name: 'Lớp A1', startsOn: '2026-12-01', endsOn: '2027-02-01', mode: 'ONLINE', capacity: 25, status: 'OPEN', activeMembers: 18, teacher: { userId: 7, displayName: 'Cô Hoa' }, ...o })
const detail = (o = {}, members = [{ userId: 20, displayName: 'Bé Lan', email: 'lan@x.vn', status: 'ACTIVE' }]) => ({
  info: cls(o),
  staff: [
    { id: 1, userId: 7, displayName: 'Cô Hoa', role: 'TEACHER', assignedFrom: '2026-11-01', assignedTo: null, active: true },
    { id: 2, userId: 8, displayName: 'Thầy Nam', role: 'ASSISTANT', assignedFrom: '2026-11-01', assignedTo: null, active: true },
  ],
  members,
})
const base = () => ({
  '/api/auth/refresh': () => json(200, auth),
  '/api/me/permissions': () => json(200, { permissions: ['class.manage'] }),
  '/api/admin/classes/courses': () => json(200, []),
  '/api/admin/classes/staff-candidates?role=TEACHER': () => json(200, []),
  '/api/admin/classes/staff-candidates?role=ASSISTANT': () => json(200, []),
  '/api/admin/classes/students/20/history': () => json(200, []),
  '/api/admin/classes?limit=20&page=1': () => json(200, { data: [], total: 0 }),
  '/api/admin/classes?status=OPEN&limit=20&page=1': () => json(200, { data: [], total: 0 }),
})
const heading = () => screen.findByRole('heading', { name: 'Lớp A1', level: 1 })

function renderHistory(entries: string[]) {
  const router = createMemoryRouter(routes, { initialEntries: entries, initialIndex: entries.length - 1 })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <AuthProvider>
        <RouterProvider router={router} />
      </AuthProvider>
    </QueryClientProvider>,
  )
  return router
}

beforeEach(() => setAccessToken(null))
afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

// ---------- Bàn phím ----------

test.each([
  ['sua', 'Sửa lớp'],
  ['kem', 'Tạo buổi kèm 1-1'],
  ['phan-cong', 'Phân công'],
  ['lich-su&hv=20', 'Lịch sử xếp lớp'],
])('Esc đóng hộp thoại ?mo=%s chưa sửa gì và bỏ ?mo khỏi URL', async (mo, title) => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  const r = renderAt(`/giao-vu/lop/5?mo=${mo}`)
  await screen.findByRole('dialog', { name: title })
  await userEvent.keyboard('{Escape}')
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(r.state.location.search).toBe('')
})

test('Esc khi form sửa lớp đã sửa: hỏi xác nhận, không đóng', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  const r = renderAt('/giao-vu/lop/5?mo=sua')
  await userEvent.type(await screen.findByLabelText('Tên lớp'), ' x')
  await userEvent.keyboard('{Escape}')
  expect(await screen.findByRole('alertdialog', { name: 'Bỏ thông tin vừa nhập?' })).toBeInTheDocument()
  expect(screen.getByRole('dialog', { name: 'Sửa lớp' })).toBeInTheDocument()
  expect(r.state.location.search).toBe('?mo=sua')
})

test('Esc ở hộp xác nhận "Bỏ thông tin vừa nhập?" đóng hộp xác nhận, quay lại form còn nguyên dữ liệu', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  renderAt('/giao-vu/lop/5?mo=sua')
  const input = await screen.findByLabelText('Tên lớp')
  await userEvent.type(input, ' x')
  await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
  await screen.findByRole('alertdialog')
  await userEvent.keyboard('{Escape}')
  await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
  expect(screen.getByRole('dialog', { name: 'Sửa lớp' })).toBeInTheDocument()
  expect(screen.getByLabelText('Tên lớp')).toHaveValue('Lớp A1 x')
})

test('Esc ở hộp xác nhận "Thu hồi trợ giảng?" chỉ đóng hộp xác nhận, hộp Phân công vẫn mở', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  renderAt('/giao-vu/lop/5?mo=phan-cong')
  const dlg = await screen.findByRole('dialog', { name: 'Phân công' })
  await userEvent.click(await within(dlg).findByRole('button', { name: 'Thao tác Thầy Nam' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Thu hồi' }))
  await screen.findByRole('alertdialog', { name: 'Thu hồi trợ giảng?' })
  await userEvent.keyboard('{Escape}')
  await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
  expect(screen.getByRole('dialog', { name: 'Phân công' })).toBeInTheDocument()
})

test('mở bằng nút: focus vào hộp thoại; đóng bằng × thì focus trả về nút Sửa', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  renderAt('/giao-vu/lop/5')
  const btn = await screen.findByRole('button', { name: 'Sửa' })
  await userEvent.click(btn)
  const dlg = await screen.findByRole('dialog', { name: 'Sửa lớp' })
  expect(dlg.contains(document.activeElement)).toBe(true)
  await userEvent.click(within(dlg).getByRole('button', { name: 'Đóng hộp thoại' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Sửa' }))
})

test('Tab và Shift+Tab không lọt ra trang nền (focus trap)', async () => {
  // jsdom không dựng bố cục: getClientRects rỗng làm bẫy Tab tự tắt, nên giả "có hiển thị".
  vi.spyOn(HTMLElement.prototype, 'getClientRects').mockReturnValue([{}] as unknown as DOMRectList)
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  renderAt('/giao-vu/lop/5?mo=kem')
  const dlg = await screen.findByRole('dialog', { name: 'Tạo buổi kèm 1-1' })
  await within(dlg).findByRole('option', { name: 'Bé Lan' })
  for (let i = 0; i < 25; i++) {
    await userEvent.tab()
    expect(dlg.contains(document.activeElement)).toBe(true)
  }
  for (let i = 0; i < 25; i++) {
    await userEvent.tab({ shift: true })
    expect(dlg.contains(document.activeElement)).toBe(true)
  }
})

// ---------- Tham số URL sai ----------

test.each(['?mo=xyz', '?mo=', '?mo=lich-su', '?mo=lich-su&hv=abc', '?mo=lich-su&hv=0', '?mo=SUA'])('%s: không mở hộp thoại, trang chi tiết vẫn hiện bình thường', async (q) => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  renderAt(`/giao-vu/lop/5${q}`)
  await heading()
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Sửa' })).toBeInTheDocument()
})

test.each(['-3', '1.5'])('?mo=lich-su&hv=%s (không phải id nguyên dương): không gọi API lịch sử với id lạ', async (hv) => {
  const calls = mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  renderAt(`/giao-vu/lop/5?mo=lich-su&hv=${hv}`)
  await heading()
  await new Promise((r) => setTimeout(r, 50))
  expect(calls.filter((c) => c.includes('/students/') && c.endsWith('/history'))).toEqual([])
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
})

test('?mo=lich-su&hv= học viên không thuộc lớp: không vỡ trang, tiêu đề phụ chung', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()), '/api/admin/classes/students/999/history': () => json(200, []) })
  renderAt('/giao-vu/lop/5?mo=lich-su&hv=999')
  const dlg = await screen.findByRole('dialog', { name: 'Lịch sử xếp lớp' })
  expect(within(dlg).getByText('Thay đổi theo thời gian của học viên')).toBeInTheDocument()
  expect(await within(dlg).findByText('Học viên chưa từng được xếp lớp.')).toBeInTheDocument()
})

test('?mo=lich-su lỗi 404 từ máy chủ: hộp thoại báo lỗi, không vỡ trang', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  renderAt('/giao-vu/lop/5?mo=lich-su&hv=777')
  const dlg = await screen.findByRole('dialog', { name: 'Lịch sử xếp lớp' })
  expect(await within(dlg).findByRole('alert')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Lớp A1', level: 1 })).toBeInTheDocument()
})

// ---------- Lớp đã đóng ----------

test.each([
  ['sua', 'Sửa lớp'],
  ['kem', 'Tạo buổi kèm 1-1'],
])('lớp đã đóng: nút bị ẩn thì ?mo=%s qua URL cũng không mở form ghi', async (mo, title) => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail({ status: 'CLOSED' })) })
  renderAt(`/giao-vu/lop/5?mo=${mo}`)
  await heading()
  expect(screen.queryByRole('button', { name: 'Sửa' })).not.toBeInTheDocument()
  expect(screen.queryByRole('dialog', { name: title })).not.toBeInTheDocument()
})

test('lớp đã đóng: ?mo=phan-cong chỉ xem, không có form đổi người, không có thao tác Thu hồi', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail({ status: 'CLOSED' })) })
  renderAt('/giao-vu/lop/5?mo=phan-cong')
  const dlg = await screen.findByRole('dialog', { name: 'Phân công' })
  expect(within(dlg).getByText('Lớp đã đóng, không sửa được phân công.')).toBeInTheDocument()
  expect(within(dlg).queryByRole('button', { name: /^Thao tác/ })).not.toBeInTheDocument()
})

// ---------- Lịch sử trình duyệt ----------

test('mở bằng link trực tiếp (?mo=sua) rồi đóng: ở lại trang chi tiết lớp, Back mới về trang trước', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  const r = renderHistory(['/giao-vu/lop', '/giao-vu/lop/5?mo=sua'])
  const dlg = await screen.findByRole('dialog', { name: 'Sửa lớp' })
  await userEvent.click(within(dlg).getByRole('button', { name: 'Đóng hộp thoại' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(r.state.location.pathname).toBe('/giao-vu/lop/5')
  expect(r.state.location.search).toBe('')
  await act(() => r.navigate(-1))
  await waitFor(() => expect(r.state.location.pathname).toBe('/giao-vu/lop'))
})

test('mở bằng nút rồi đóng: không để thừa mục lịch sử, Back về trang trước trang chi tiết', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  const r = renderHistory(['/giao-vu/lop', '/giao-vu/lop/5'])
  await userEvent.click(await screen.findByRole('button', { name: 'Sửa' }))
  const dlg = await screen.findByRole('dialog', { name: 'Sửa lớp' })
  await userEvent.click(within(dlg).getByRole('button', { name: 'Đóng hộp thoại' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(r.state.location.pathname + r.state.location.search).toBe('/giao-vu/lop/5')
  await act(() => r.navigate(-1))
  await waitFor(() => expect(r.state.location.pathname).toBe('/giao-vu/lop'))
})

test('đường dẫn cũ /phan-cong rồi đóng: không quay lại đường dẫn cũ (không lặp chuyển hướng)', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  const r = renderHistory(['/giao-vu/giao-vien', '/giao-vu/lop/5/phan-cong'])
  const dlg = await screen.findByRole('dialog', { name: 'Phân công' })
  await userEvent.click(within(dlg).getByRole('button', { name: 'Đóng' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(r.state.location.pathname + r.state.location.search).toBe('/giao-vu/lop/5')
  await act(() => r.navigate(-1))
  await waitFor(() => expect(r.state.location.pathname).toBe('/giao-vu/giao-vien'))
})

test('đường dẫn cũ id không phải số: không vỡ, không gọi API với NaN', async () => {
  const calls = mockApi({ ...base() })
  renderAt('/giao-vu/lop/abc/sua')
  await waitFor(() => expect(calls.some((c) => c.startsWith('/api/me/permissions'))).toBe(true))
  await new Promise((r) => setTimeout(r, 50))
  expect(calls.some((c) => c.includes('NaN'))).toBe(false)
})

// ---------- XSS ----------

test('tên lớp và tên học viên chứa HTML hiển thị dạng chữ trong tiêu đề phụ hộp thoại', async () => {
  const evil = '<img src=x onerror="window.__xss194=1">'
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, detail({ name: evil }, [{ userId: 20, displayName: evil, email: 'x@x.vn', status: 'ACTIVE' }])),
  })
  renderAt('/giao-vu/lop/5?mo=lich-su&hv=20')
  const dlg = await screen.findByRole('dialog', { name: 'Lịch sử xếp lớp' })
  expect(within(dlg).getByText(`${evil} · thay đổi theo thời gian`)).toBeInTheDocument()
  expect(document.querySelector('img[src="x"]')).toBeNull()
  expect((window as unknown as { __xss194?: number }).__xss194).toBeUndefined()
})

// ---------- Chồng hộp thoại (dialogStack) ----------

test('Tab khi hộp xác nhận lồng trong popup đang mở: focus ở lại trong hộp xác nhận', async () => {
  vi.spyOn(HTMLElement.prototype, 'getClientRects').mockReturnValue([{}] as unknown as DOMRectList)
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  renderAt('/giao-vu/lop/5?mo=sua')
  await userEvent.type(await screen.findByLabelText('Tên lớp'), ' x')
  await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
  const ask = await screen.findByRole('alertdialog', { name: 'Bỏ thông tin vừa nhập?' })
  for (let i = 0; i < 6; i++) {
    await userEvent.tab()
    expect(ask.contains(document.activeElement)).toBe(true)
  }
  for (let i = 0; i < 6; i++) {
    await userEvent.tab({ shift: true })
    expect(ask.contains(document.activeElement)).toBe(true)
  }
})

test('hộp xác nhận trên cùng đang gửi (busy) nuốt Esc: không đóng nó, cũng không đóng popup Phân công bên dưới', async () => {
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, detail()),
    '/api/admin/classes/5/staff/2': () => new Promise<Response>(() => {}) as unknown as Response, // treo: giữ trạng thái đang gửi
  })
  const r = renderAt('/giao-vu/lop/5?mo=phan-cong')
  const dlg = await screen.findByRole('dialog', { name: 'Phân công' })
  await userEvent.click(await within(dlg).findByRole('button', { name: 'Thao tác Thầy Nam' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Thu hồi' }))
  const ask = await screen.findByRole('alertdialog', { name: 'Thu hồi trợ giảng?' })
  await userEvent.click(within(ask).getByRole('button', { name: 'Thu hồi' }))
  await waitFor(() => expect(within(ask).getByRole('button', { name: 'Không' })).toBeDisabled())
  await userEvent.keyboard('{Escape}')
  expect(screen.getByRole('alertdialog', { name: 'Thu hồi trợ giảng?' })).toBeInTheDocument()
  expect(screen.getByRole('dialog', { name: 'Phân công' })).toBeInTheDocument()
  expect(r.state.location.search).toBe('?mo=phan-cong')
})

test('sau khi hộp xác nhận đóng bằng Esc, Esc tiếp theo đóng popup bên dưới (chồng được gỡ đúng)', async () => {
  mockApi({ ...base(), '/api/classes/5': () => json(200, detail()) })
  const r = renderAt('/giao-vu/lop/5?mo=phan-cong')
  const dlg = await screen.findByRole('dialog', { name: 'Phân công' })
  await userEvent.click(await within(dlg).findByRole('button', { name: 'Thao tác Thầy Nam' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Thu hồi' }))
  await screen.findByRole('alertdialog')
  await userEvent.keyboard('{Escape}')
  await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
  await userEvent.keyboard('{Escape}')
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  expect(r.state.location.search).toBe('')
})
