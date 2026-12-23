import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Tester #192 (giao diện gọn): nút xếp từng dòng, thanh chọn, tiêu đề và danh sách lớp trong hộp chọn lớp.
const page = (data: unknown[]) => json(200, { data, nextCursor: null })
const row = (id: number, name: string, courseId = 3) => ({ enrollmentId: 100 + id, userId: id, displayName: name, email: `hv${id}@x.vn`, courseId, courseTitle: `Khóa ${courseId}`, purchasedAt: '2026-11-20T03:00:00Z' })
const slots = [{ dayOfWeek: 4, start: '19:00', end: '20:30' }]
const cls = (o = {}) => ({ id: 5, courseId: 3, courseTitle: 'Khóa 3', name: 'Lớp A1', startsOn: '2026-12-01', endsOn: '2027-02-01', mode: 'ONLINE', capacity: 25, status: 'OPEN', activeMembers: 18, teacher: { userId: 7, displayName: 'Cô Hoa' }, weeklySlots: slots, ...o })
const courses = [{ id: 3, title: 'Khóa 3', slug: 'a', status: 'PUBLISHED' }]
const base = () => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.manage'] }), '/api/admin/classes/courses': () => json(200, courses) })
const classes = (list: unknown[]) => ({ '/api/admin/classes?status=OPEN&courseId=3&limit=100': () => page(list), '/api/admin/classes?status=CLOSED&courseId=3&limit=20': () => page([]) })
const before = (a: Element, b: Element) => !!(a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING)

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('chưa lọc khóa: không ô tích, có gợi ý; nút "Xếp lớp ›" từng dòng mở hộp "Xếp {tên} vào lớp", không có Trước → Sau, gọi xếp lẻ', async () => {
  const urls: string[] = []
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?limit=20&page=1': () => page([row(1, 'An'), row(2, 'Bình')]),
    ...classes([cls()]),
    '/api/admin/classes/5/members': (b) => {
      urls.push(`single ${JSON.stringify(b)}`)
      return json(201, {})
    },
  })
  renderAt('/giao-vu')
  expect(await screen.findByText('Chọn khóa học để xếp nhiều người cùng lúc.')).toBeInTheDocument()
  expect(screen.queryAllByRole('checkbox')).toHaveLength(0)
  const btn = screen.getByRole('button', { name: 'Xếp lớp cho Bình' })
  expect(btn).toHaveTextContent('Xếp lớp ›')
  await userEvent.click(btn)
  const dlg = await screen.findByRole('alertdialog', { name: 'Xếp Bình vào lớp' })
  await userEvent.click(await within(dlg).findByRole('radio', { name: /Lớp A1/ }))
  expect(within(dlg).queryByText(/Trước:/)).not.toBeInTheDocument()
  await userEvent.click(within(dlg).getByRole('button', { name: 'Xác nhận xếp lớp' }))
  expect(await screen.findByText('Đã xếp 1 học viên vào lớp Lớp A1')).toBeInTheDocument()
  expect(urls).toEqual(['single {"userId":2}'])
})

test('đã chọn 3 người, xếp lẻ một người bằng nút dòng: chỉ người đó rời lựa chọn, thanh chọn còn "Xếp lớp cho 2 người"', async () => {
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page([row(1, 'An'), row(2, 'Bình'), row(3, 'Chi')]),
    ...classes([cls()]),
    '/api/admin/classes/5/members': () => json(201, {}),
  })
  renderAt('/giao-vu?courseId=3')
  await userEvent.click(await screen.findByLabelText('Chọn hết trang'))
  const bar = screen.getByRole('region', { name: 'Thao tác với học viên đã chọn' })
  expect(within(bar).getByRole('button', { name: 'Xếp lớp cho 3 người' })).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Xếp lớp cho Bình' }))
  const dlg = await screen.findByRole('alertdialog', { name: 'Xếp Bình vào lớp' })
  await userEvent.click(await within(dlg).findByRole('radio', { name: /Lớp A1/ }))
  await userEvent.click(within(dlg).getByRole('button', { name: 'Xác nhận xếp lớp' }))
  await screen.findByText('Đã xếp 1 học viên vào lớp Lớp A1')
  const bar2 = screen.getByRole('region', { name: 'Thao tác với học viên đã chọn' })
  expect(within(bar2).getByText('Đã chọn 2 học viên')).toBeInTheDocument()
  expect(within(bar2).getByRole('button', { name: 'Xếp lớp cho 2 người' })).toBeInTheDocument()
  expect(screen.getByLabelText('Chọn An')).toBeChecked()
  expect(screen.getByLabelText('Chọn Chi')).toBeChecked()
  expect(screen.getByLabelText('Chọn Bình')).not.toBeChecked()
})

test('xếp 5 người: tiêu đề "Xếp 5 học viên vào lớp", hiện 3 tên + "+2"; lớp đủ chỗ đứng trước, lớp thiếu chỗ dưới nhóm "Không đủ chỗ"', async () => {
  const people = ['An', 'Bình', 'Chi', 'Dũng', 'Em'].map((n, i) => row(i + 1, n))
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page(people),
    // Thứ tự máy chủ trả xen kẽ: thiếu, đủ, thiếu, đủ.
    ...classes([
      cls({ id: 11, name: 'Lớp thiếu 1', activeMembers: 22 }),
      cls({ id: 12, name: 'Lớp đủ 1', activeMembers: 10 }),
      cls({ id: 13, name: 'Lớp thiếu 2', activeMembers: 25 }),
      cls({ id: 14, name: 'Lớp đủ 2', activeMembers: 20, weeklySlots: [], teacher: null }),
    ]),
  })
  renderAt('/giao-vu?courseId=3')
  await userEvent.click(await screen.findByLabelText('Chọn hết trang'))
  await userEvent.click(screen.getByRole('button', { name: 'Xếp lớp cho 5 người' }))
  const dlg = await screen.findByRole('alertdialog', { name: 'Xếp 5 học viên vào lớp' })
  expect(within(dlg).getByText(/^An, Bình, Chi \+2 ·/)).toBeInTheDocument()
  const ok1 = await within(dlg).findByRole('radio', { name: /Lớp đủ 1/ })
  const ok2 = within(dlg).getByRole('radio', { name: /Lớp đủ 2/ })
  const lack1 = within(dlg).getByRole('radio', { name: /Lớp thiếu 1/ })
  const lack2 = within(dlg).getByRole('radio', { name: /Lớp thiếu 2/ })
  const header = within(dlg).getByText('Không đủ chỗ')
  expect(before(ok1, ok2) && before(ok2, header) && before(header, lack1) && before(lack1, lack2)).toBe(true)
  expect(ok1).toBeEnabled()
  expect(ok2).toBeEnabled()
  expect(lack1).toBeDisabled()
  expect(lack2).toBeDisabled()
  expect(within(dlg).getByText('Không đủ chỗ cho 5 người')).toBeInTheDocument()
  expect(within(dlg).getByText('Đầy sĩ số')).toBeInTheDocument()
})

test('dòng lớp hai tầng: tên + "còn X/Y"; lịch · GV · dd/MM/yy – dd/MM/yy; thiếu lịch/GV tô màu cảnh báo', async () => {
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page([row(1, 'An')]),
    ...classes([cls(), cls({ id: 6, name: 'Lớp trống', activeMembers: 0, capacity: 10, weeklySlots: [], teacher: null, startsOn: '2027-01-15', endsOn: '2027-04-30' })]),
  })
  renderAt('/giao-vu?courseId=3')
  await userEvent.click(await screen.findByRole('button', { name: 'Xếp lớp cho An' }))
  const dlg = await screen.findByRole('alertdialog', { name: 'Xếp An vào lớp' })
  const a1 = (await within(dlg).findByRole('radio', { name: /Lớp A1/ })).closest('label')!
  expect(within(a1).getByText('còn 7/25')).toBeInTheDocument()
  expect(a1).toHaveTextContent('T5 · 19:00–20:30 · Cô Hoa · 01/12/26 – 01/02/27')
  expect(within(a1).getByText('T5 · 19:00–20:30')).not.toHaveClass('text-reward-fg')
  const empty = within(dlg).getByRole('radio', { name: /Lớp trống/ }).closest('label')!
  expect(within(empty).getByText('còn 10/10')).toBeInTheDocument()
  expect(empty).toHaveTextContent('Chưa có lịch · Chưa phân công GV · 15/01/27 – 30/04/27')
  expect(within(empty).getByText('Chưa có lịch')).toHaveClass('text-reward-fg')
  expect(within(empty).getByText('Chưa phân công GV')).toHaveClass('text-reward-fg')
})

test('tên học viên/lớp/GV chứa HTML hiển thị dạng chữ, không tạo phần tử (XSS)', async () => {
  const evil = '<img src=x onerror="window.__xss=1">'
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page([row(1, evil), row(2, 'Bình')]),
    ...classes([cls({ name: `<b>${evil}</b>`, teacher: { userId: 7, displayName: evil } })]),
  })
  renderAt('/giao-vu?courseId=3')
  await userEvent.click(await screen.findByLabelText('Chọn hết trang'))
  await userEvent.click(screen.getByRole('button', { name: 'Xếp lớp cho 2 người' }))
  const dlg = await screen.findByRole('alertdialog', { name: 'Xếp 2 học viên vào lớp' })
  await within(dlg).findByRole('radio')
  expect(dlg).toHaveTextContent(`${evil}, Bình`)
  await userEvent.click(within(dlg).getByRole('button', { name: 'Hủy' }))
  await userEvent.click(screen.getByRole('button', { name: `Xếp lớp cho ${evil}` }))
  expect(await screen.findByRole('alertdialog', { name: `Xếp ${evil} vào lớp` })).toBeInTheDocument()
  await waitFor(() => expect(document.querySelector('img[src="x"], b')).toBeNull())
  expect((window as unknown as { __xss?: number }).__xss).toBeUndefined()
})
