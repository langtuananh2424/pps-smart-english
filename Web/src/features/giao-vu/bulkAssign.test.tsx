import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { fmtSlots } from './ui'

// FR-CLS-03 (D-243, D-244): chọn nhiều học viên ở danh sách chờ, chọn lớp có lịch, xếp cả nhóm.
const page = (data: unknown[]) => json(200, { data, nextCursor: null })
const row = (id: number, name: string, courseId = 3) => ({ enrollmentId: id, userId: id, displayName: name, email: `${name}@x.vn`, courseId, courseTitle: `Khóa ${courseId}`, purchasedAt: '2026-11-20T03:00:00Z' })
const cls = (o = {}) => ({ id: 5, courseId: 3, courseTitle: 'Khóa 3', name: 'Lớp A1', startsOn: '2026-12-01', endsOn: '2027-02-01', mode: 'ONLINE', capacity: 25, status: 'OPEN', activeMembers: 18, teacher: { userId: 7, displayName: 'Cô Hoa' }, weeklySlots: [{ dayOfWeek: 4, start: '19:00', end: '20:30' }, { dayOfWeek: 6, start: '19:00', end: '20:30' }], ...o })
const courses = [{ id: 3, title: 'Khóa 3', slug: 'a', status: 'PUBLISHED' }, { id: 4, title: 'Khóa 4', slug: 'b', status: 'PUBLISHED' }]
const base = () => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.manage'] }), '/api/admin/classes/courses': () => json(200, courses) })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('fmtSlots: một khung giờ, nhiều khung giờ, chưa có lịch', () => {
  expect(fmtSlots([{ dayOfWeek: 4, start: '19:00', end: '20:30' }, { dayOfWeek: 6, start: '19:00', end: '20:30' }])).toBe('T5, T7 · 19:00–20:30')
  expect(fmtSlots([{ dayOfWeek: 2, start: '18:00', end: '19:30' }, { dayOfWeek: 5, start: '19:00', end: '20:30' }, { dayOfWeek: 7, start: '19:00', end: '20:30' }])).toBe('T3 18:00–19:30 · T6, CN 19:00–20:30')
  expect(fmtSlots([])).toBe('Chưa có lịch')
})

test('chọn học viên: khóa khác bị vô hiệu, chọn hết trang cần lọc khóa', async () => {
  const rows = () => page([row(1, 'An'), row(2, 'Bình'), row(3, 'Chi', 4)])
  mockApi({ ...base(), '/api/admin/classes/waiting?limit=20&page=1': rows, '/api/admin/classes/waiting?courseId=3&limit=20&page=1': rows })
  // Chưa lọc khóa: không có ô tích, chỉ có dòng gợi ý.
  const first = renderAt('/giao-vu')
  expect(await screen.findByText('Chọn khóa học để xếp nhiều người cùng lúc.')).toBeInTheDocument()
  expect(screen.queryByLabelText('Chọn hết trang')).not.toBeInTheDocument()
  expect(screen.queryByLabelText('Chọn An')).not.toBeInTheDocument()
  await first.navigate('/giao-vu?courseId=3')
  await screen.findByLabelText('Chọn hết trang')
  await userEvent.click(screen.getByLabelText('Chọn An'))
  expect(screen.getByText('Đã chọn 1 học viên')).toBeInTheDocument()
  expect(screen.getByLabelText('Chọn Chi')).toBeDisabled()
  expect(screen.getByLabelText('Chọn Chi')).toHaveAttribute('title', 'Chỉ chọn được học viên cùng một khóa')
  expect(screen.getByLabelText('Chọn Bình')).toBeEnabled()
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ chọn' }))
  expect(screen.getByLabelText('Chọn Chi')).toBeEnabled()
})

test('chọn hết trang khi đã lọc khóa, tối đa 50 thì không tích thêm', async () => {
  const many = Array.from({ length: 60 }, (_, i) => row(i + 1, `HV${i + 1}`))
  mockApi({ ...base(), '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page(many) })
  renderAt('/giao-vu?courseId=3')
  const all = await screen.findByLabelText('Chọn hết trang')
  await waitFor(() => expect(all).toBeEnabled())
  await userEvent.click(all)
  expect(screen.getByText(/Đã chọn 50 học viên/)).toBeInTheDocument()
  expect(screen.getByLabelText('Chọn HV51')).toBeDisabled()
  expect(screen.getByLabelText('Chọn HV51')).toHaveAttribute('title', 'Tối đa 50 học viên một lần')
  expect(screen.getByLabelText('Chọn HV1')).toBeEnabled() // bỏ được người đã chọn
})

test('xếp nhiều người: lịch, giáo viên, chỗ trống hiện ra; lớp thiếu chỗ bị khóa; thành công báo và xóa lựa chọn', async () => {
  const posts: unknown[] = []
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page([row(1, 'An'), row(2, 'Bình'), row(3, 'Chi')]),
    '/api/admin/classes?status=OPEN&courseId=3&limit=100': () => page([cls(), cls({ id: 6, name: 'Lớp sắp đầy', startsOn: '2026-12-05', endsOn: '2027-03-05', activeMembers: 23, teacher: null, weeklySlots: [] })]),
    '/api/admin/classes?status=CLOSED&courseId=3&limit=20': () => page([]),
    '/api/admin/classes/5/members/bulk': (b) => {
      posts.push(b)
      return json(201, { classId: 5, assigned: 3, members: [] })
    },
  })
  renderAt('/giao-vu?courseId=3')
  await userEvent.click(await screen.findByLabelText('Chọn hết trang'))
  await userEvent.click(screen.getByRole('button', { name: /^Xếp lớp cho \d+ người$/ }))
  const a1 = await screen.findByRole('radio', { name: /Lớp A1/ })
  expect(within(a1.closest('label')!).getByText('T5, T7 · 19:00–20:30')).toBeInTheDocument()
  expect(screen.getByText('Cô Hoa')).toBeInTheDocument()
  expect(screen.getByText(/01\/12\/26 – 01\/02\/27/)).toBeInTheDocument()
  expect(screen.getByText('còn 7/25')).toBeInTheDocument()
  expect(screen.getByRole('radio', { name: /Lớp sắp đầy/ })).toBeDisabled()
  expect(screen.getByText('Không đủ chỗ cho 3 người')).toBeInTheDocument()
  expect(screen.getByText('Chưa có lịch')).toBeInTheDocument()
  expect(screen.getByText('Chưa phân công GV')).toBeInTheDocument()
  await userEvent.click(a1)
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận xếp lớp' }))
  expect(await screen.findByText('Đã xếp 3 học viên vào lớp Lớp A1')).toBeInTheDocument()
  expect(posts).toEqual([{ userIds: [1, 2, 3] }])
  expect(screen.queryByText(/Đã chọn/)).not.toBeInTheDocument()
})

test('bulk_rejected: giữ hộp mở, hiện số chỗ và từng người kèm lý do, giữ lựa chọn', async () => {
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?courseId=3&limit=20&page=1': () => page([row(1, 'An'), row(2, 'Bình')]),
    '/api/admin/classes?status=OPEN&courseId=3&limit=100': () => page([cls()]),
    '/api/admin/classes?status=CLOSED&courseId=3&limit=20': () => page([]),
    '/api/admin/classes/5/members/bulk': () =>
      json(409, { error: { code: 'bulk_rejected', message: 'Có học viên không xếp được, chưa xếp ai', details: { seatsLeft: 7, requested: 2, rejected: [{ userId: 2, name: 'Bình', reason: 'not_eligible', message: 'Chưa mua khóa hoặc đã hết hạn' }] } } }),
  })
  renderAt('/giao-vu?courseId=3')
  await userEvent.click(await screen.findByLabelText('Chọn hết trang'))
  await userEvent.click(screen.getByRole('button', { name: /^Xếp lớp cho \d+ người$/ }))
  await userEvent.click(await screen.findByRole('radio', { name: /Lớp A1/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận xếp lớp' }))
  expect(await screen.findByText('Xếp lớp bị từ chối')).toBeInTheDocument()
  expect(screen.getByText('Lớp còn 7 chỗ, cần 2 chỗ.')).toBeInTheDocument()
  expect(screen.getByText('Bình: Chưa mua khóa hoặc đã hết hạn')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
  expect(screen.getByText(/Đã chọn 2 học viên/)).toBeInTheDocument()
})
