import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Tester #192 (FR-CLS-03, D-243, D-244): điểm ghép giữa xếp nhiều, xếp lẻ và chuyển lớp; biên chọn; hiển thị lỗi.
const page = (data: unknown[]) => json(200, { data, nextCursor: null })
const paged = (data: unknown[], total: number) => json(200, { data, total })
const row = (id: number, name: string | null, courseId = 3) => ({ enrollmentId: id, userId: id, displayName: name, email: `hv${id}@x.vn`, courseId, courseTitle: `Khóa ${courseId}`, purchasedAt: '2026-11-20T03:00:00Z' })
const cls = (o = {}) => ({ id: 5, courseId: 3, courseTitle: 'Khóa 3', name: 'Lớp A1', startsOn: '2026-12-01', endsOn: '2027-02-01', mode: 'ONLINE', capacity: 25, status: 'OPEN', activeMembers: 18, teacher: { userId: 7, displayName: 'Cô Hoa' }, weeklySlots: [], ...o })
const courses = [{ id: 3, title: 'Khóa 3', slug: 'a', status: 'PUBLISHED' }, { id: 4, title: 'Khóa 4', slug: 'b', status: 'PUBLISHED' }]
const base = () => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.manage'] }), '/api/admin/classes/courses': () => json(200, courses) })
const openOf3 = (list: unknown[]) => ({ '/api/admin/classes?status=OPEN&courseId=3&limit=100': () => page(list), '/api/admin/classes?status=CLOSED&courseId=3&limit=20': () => page([]) })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('chuyển lớp từ chi tiết lớp vẫn gọi transfer, bỏ lớp hiện tại, lớp đầy bị khóa, lớp còn đúng 1 chỗ chọn được', async () => {
  const posts: { url: string; body: unknown }[] = []
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, { info: cls(), staff: [], members: [{ userId: 20, displayName: 'Bé Lan', email: 'lan@x.vn', status: 'ACTIVE' }] }),
    ...openOf3([cls(), cls({ id: 6, name: 'Lớp đầy', activeMembers: 25 }), cls({ id: 7, name: 'Lớp còn 1', activeMembers: 24 })]),
    '/api/admin/classes/5/members/20/transfer': (b) => {
      posts.push({ url: 'transfer', body: b })
      return json(200, {})
    },
    '/api/admin/classes/7/members/bulk': (b) => {
      posts.push({ url: 'bulk', body: b })
      return json(201, {})
    },
  })
  renderAt('/giao-vu/lop/5')
  await userEvent.click(await screen.findByRole('button', { name: 'Thao tác Bé Lan' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Chuyển lớp' }))
  const dlg = await screen.findByRole('alertdialog')
  expect(within(dlg).getByRole('heading', { name: 'Chuyển lớp' })).toBeInTheDocument()
  expect(within(dlg).getByText(/Bé Lan · chỉ chọn được/)).toBeInTheDocument()
  await within(dlg).findByRole('radio', { name: /Lớp còn 1/ })
  expect(within(dlg).queryByRole('radio', { name: /Lớp A1/ })).not.toBeInTheDocument()
  expect(within(dlg).getByRole('radio', { name: /Lớp đầy/ })).toBeDisabled()
  expect(within(dlg).getByText('Đầy sĩ số')).toBeInTheDocument()
  await userEvent.click(within(dlg).getByRole('radio', { name: /Lớp còn 1/ }))
  expect(within(dlg).getByText(/Trước: Lớp A1/)).toBeInTheDocument()
  await userEvent.click(within(dlg).getByRole('button', { name: 'Xác nhận chuyển lớp' }))
  await waitFor(() => expect(posts).toEqual([{ url: 'transfer', body: { toClassId: 7 } }]))
  await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
})

test('đổi khóa lọc thì xóa lựa chọn', async () => {
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page([row(1, 'An'), row(2, 'Bình')]),
    '/api/admin/classes/waiting?courseId=4&limit=20&page=1': () => page([row(9, 'Dũng', 4)]),
  })
  renderAt('/giao-vu?courseId=3')
  await userEvent.click(await screen.findByLabelText('Chọn An'))
  expect(screen.getByText('Đã chọn 1 học viên')).toBeInTheDocument()
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Khóa học' }), '4')
  await screen.findByLabelText('Chọn Dũng')
  expect(screen.queryByText(/Đã chọn/)).not.toBeInTheDocument()
  expect(screen.getByLabelText('Chọn Dũng')).toBeEnabled()
})

test('lựa chọn giữ qua trang; chọn hết trang 2 không vượt 50', async () => {
  const p1 = Array.from({ length: 20 }, (_, i) => row(i + 1, `HV${i + 1}`))
  const p2 = Array.from({ length: 20 }, (_, i) => row(i + 21, `HV${i + 21}`))
  const p3 = Array.from({ length: 20 }, (_, i) => row(i + 41, `HV${i + 41}`))
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => paged(p1, 60),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=2': () => paged(p2, 60),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=3': () => paged(p3, 60),
  })
  renderAt('/giao-vu?courseId=3')
  const all = await screen.findByLabelText('Chọn hết trang')
  await waitFor(() => expect(all).toBeEnabled())
  await userEvent.click(all)
  await userEvent.click(screen.getByRole('button', { name: 'Trang 2' }))
  await screen.findByLabelText('Chọn HV21')
  await userEvent.click(screen.getByLabelText('Chọn hết trang'))
  expect(screen.getByText(/Đã chọn 40 học viên/)).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Trang 3' }))
  await screen.findByLabelText('Chọn HV41')
  await userEvent.click(screen.getByLabelText('Chọn hết trang'))
  expect(screen.getByText(/Đã chọn 50 học viên/)).toBeInTheDocument()
  expect(screen.getByLabelText('Chọn HV51')).toBeDisabled()
})

test('tích một người rồi bấm Xếp lớp ở thanh chọn: gọi xếp lẻ, không gọi bulk', async () => {
  const urls: string[] = []
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page([row(1, 'An'), row(2, 'Bình')]),
    ...openOf3([cls()]),
    '/api/admin/classes/5/members': () => {
      urls.push('single')
      return json(201, {})
    },
    '/api/admin/classes/5/members/bulk': () => {
      urls.push('bulk')
      return json(201, {})
    },
  })
  renderAt('/giao-vu?courseId=3')
  await userEvent.click(await screen.findByLabelText('Chọn An'))
  const bar = screen.getByRole('region', { name: 'Thao tác với học viên đã chọn' })
  await userEvent.click(within(bar).getByRole('button', { name: /^Xếp lớp cho \d+ người$/ }))
  await userEvent.click(await screen.findByRole('radio', { name: /Lớp A1/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận xếp lớp' }))
  expect(await screen.findByText('Đã xếp 1 học viên vào lớp Lớp A1')).toBeInTheDocument()
  expect(urls).toEqual(['single'])
})

test('lớp còn vừa đủ chỗ cho cả nhóm thì chọn được; 409 class_closed hiện thông điệp máy chủ', async () => {
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page([row(1, 'An'), row(2, 'Bình'), row(3, 'Chi')]),
    ...openOf3([cls({ activeMembers: 22 })]),
    '/api/admin/classes/5/members/bulk': () => json(409, { error: { code: 'class_closed', message: 'Lớp đã đóng' } }),
  })
  renderAt('/giao-vu?courseId=3')
  await userEvent.click(await screen.findByLabelText('Chọn hết trang'))
  await userEvent.click(screen.getByRole('button', { name: /^Xếp lớp cho \d+ người$/ }))
  const r = await screen.findByRole('radio', { name: /Lớp A1/ })
  expect(r).toBeEnabled()
  expect(screen.getByText('còn 3/25')).toBeInTheDocument()
  await userEvent.click(r)
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận xếp lớp' }))
  const alert = await screen.findByRole('alert')
  expect(within(alert).getByText('Lớp đã đóng')).toBeInTheDocument()
  expect(screen.getByRole('alertdialog')).toBeInTheDocument()
})

test('bulk_rejected: lớp hết chỗ và người không có tên dùng #id', async () => {
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page([row(1, 'An'), row(2, 'Bình')]),
    ...openOf3([cls()]),
    '/api/admin/classes/5/members/bulk': () =>
      json(409, { error: { code: 'bulk_rejected', message: 'Có học viên không xếp được, chưa xếp ai', details: { seatsLeft: 0, requested: 2, rejected: [{ userId: 2, name: null, reason: 'not_student', message: 'Không tìm thấy tài khoản học viên' }] } } }),
  })
  renderAt('/giao-vu?courseId=3')
  await userEvent.click(await screen.findByLabelText('Chọn hết trang'))
  await userEvent.click(screen.getByRole('button', { name: /^Xếp lớp cho \d+ người$/ }))
  await userEvent.click(await screen.findByRole('radio', { name: /Lớp A1/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận xếp lớp' }))
  expect(await screen.findByText('Lớp còn 0 chỗ, cần 2 chỗ.')).toBeInTheDocument()
  expect(screen.getByText('#2: Không tìm thấy tài khoản học viên')).toBeInTheDocument()
})
