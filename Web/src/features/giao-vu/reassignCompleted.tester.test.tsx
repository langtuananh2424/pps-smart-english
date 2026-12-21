import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'

// Tester #197 (D-246): công tắc "Cho xếp lại học viên đã học xong" và nhãn lớp đã học xong ở Chờ xếp lớp.
const page = (data: unknown[]) => json(200, { data, nextCursor: null, total: data.length })
const courses = [{ id: 3, title: 'Khóa 3', slug: 'a', status: 'PUBLISHED' }]
const base = () => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: ['class.manage'] }), '/api/admin/classes/courses': () => json(200, courses) })
const row = (id: number, name: string, completedClassName: string | null) => ({
  enrollmentId: 100 + id, userId: id, displayName: name, email: `hv${id}@x.vn`, courseId: 3, courseTitle: 'Khóa 3', purchasedAt: '2026-11-20T03:00:00Z', completedClassName,
})
const LABEL = 'Cho xếp lại học viên đã học xong'

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

/** Máy chủ giả giữ trạng thái: GET trả giá trị đã lưu gần nhất. */
function settingsServer(initial: boolean, putReply?: () => Response) {
  let stored = { reminderMinutes: 60, assignmentReminderHours: 24, allowReassignCompleted: initial }
  const puts: unknown[] = []
  let gets = 0
  const handlers = {
    ...base(),
    '/api/admin/classes/settings': (b: unknown, init?: RequestInit) => {
      if (init?.method === 'PUT') {
        puts.push(b)
        if (putReply) return putReply()
        stored = { ...stored, ...(b as object) }
        return json(200, stored)
      }
      gets++
      return json(200, stored)
    },
  }
  return { handlers, puts, gets: () => gets }
}

test('công tắc hiện đúng giá trị máy chủ đang bật, có tên truy cập được và đổi bằng bàn phím', async () => {
  const srv = settingsServer(true)
  mockApi(srv.handlers)
  renderAt('/giao-vu/cai-dat')
  const box = await screen.findByRole('checkbox', { name: LABEL })
  expect(box).toBeChecked()
  box.focus()
  await userEvent.keyboard(' ')
  expect(box).not.toBeChecked()
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  expect(await screen.findByText('Đã lưu cài đặt.')).toBeInTheDocument()
  expect(srv.puts).toEqual([{ reminderMinutes: 60, assignmentReminderHours: 24, allowReassignCompleted: false }])
  // lưu xong thì tải lại cài đặt từ máy chủ (invalidate), ô vẫn khớp giá trị đã lưu
  await waitFor(() => expect(srv.gets()).toBeGreaterThanOrEqual(2))
  expect(screen.getByRole('checkbox', { name: LABEL })).not.toBeChecked()
})

test('máy chủ cũ không trả trường cờ: ô tắt, không lỗi giao diện', async () => {
  mockApi({ ...base(), '/api/admin/classes/settings': () => json(200, { reminderMinutes: 60, assignmentReminderHours: 24 }) })
  renderAt('/giao-vu/cai-dat')
  expect(await screen.findByRole('checkbox', { name: LABEL })).not.toBeChecked()
})

test('lưu lỗi máy chủ: báo lỗi, không báo đã lưu, ô giữ lựa chọn của người dùng, bấm lại gửi lại', async () => {
  let fail = true
  const srv = settingsServer(false, () => (fail ? json(500, { error: { code: 'internal_error', message: 'Đã có lỗi xảy ra, vui lòng thử lại' } }) : json(200, { reminderMinutes: 60, assignmentReminderHours: 24, allowReassignCompleted: true })))
  mockApi(srv.handlers)
  renderAt('/giao-vu/cai-dat')
  const box = await screen.findByRole('checkbox', { name: LABEL })
  await userEvent.click(box)
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  await waitFor(() => expect(srv.puts).toHaveLength(1))
  expect(await screen.findByText(/lỗi/i)).toBeInTheDocument()
  expect(screen.queryByText('Đã lưu cài đặt.')).not.toBeInTheDocument()
  expect(screen.getByRole('checkbox', { name: LABEL })).toBeChecked()
  fail = false
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  expect(await screen.findByText('Đã lưu cài đặt.')).toBeInTheDocument()
  expect(srv.puts[1]).toEqual({ reminderMinutes: 60, assignmentReminderHours: 24, allowReassignCompleted: true })
})

test('lưu bị 403: hiện thông điệp máy chủ, không báo đã lưu', async () => {
  const srv = settingsServer(false, () => apiError(403, 'Bạn không có quyền thực hiện thao tác này'))
  mockApi(srv.handlers)
  renderAt('/giao-vu/cai-dat')
  await userEvent.click(await screen.findByRole('checkbox', { name: LABEL }))
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  expect(await screen.findByText('Bạn không có quyền thực hiện thao tác này')).toBeInTheDocument()
  expect(screen.queryByText('Đã lưu cài đặt.')).not.toBeInTheDocument()
})

test('nhãn lớp đã học xong: tên lớp chứa HTML hiện dạng chữ, không chèn phần tử', async () => {
  const evil = '<img src=x onerror="window.__xss=1"><b>Lớp X</b>'
  mockApi({ ...base(), '/api/admin/classes/waiting?limit=20&page=1': () => page([row(1, 'An', evil), row(2, 'Bình', ''), row(3, 'Chi', null)]) })
  renderAt('/giao-vu')
  expect(await screen.findByText(`Đã học xong lớp ${evil}`)).toBeInTheDocument()
  expect(document.querySelector('img[src="x"]')).toBeNull()
  expect(document.querySelector('main b, table b')).toBeNull()
  expect((window as unknown as { __xss?: number }).__xss).toBeUndefined()
  // chuỗi rỗng và null đều không có nhãn
  expect(screen.getAllByText(/Đã học xong lớp/)).toHaveLength(1)
})

test('xếp lẻ người đã học xong bị từ chối not_waiting (cài đặt vừa tắt): hiện lý do của máy chủ', async () => {
  const cls = { id: 5, courseId: 3, courseTitle: 'Khóa 3', name: 'Lớp A1', startsOn: '2026-12-01', endsOn: '2027-02-01', mode: 'ONLINE', capacity: 25, status: 'OPEN', activeMembers: 1, teacher: null, weeklySlots: [] }
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?limit=20&page=1': () => page([row(1, 'An', 'Lớp cũ')]),
    '/api/admin/classes?status=OPEN&courseId=3&limit=100': () => page([cls]),
    '/api/admin/classes?status=CLOSED&courseId=3&limit=20': () => page([]),
    '/api/admin/classes/5/members': () => json(409, { error: { code: 'not_waiting', message: 'Không còn trong danh sách chờ xếp lớp' } }),
  })
  renderAt('/giao-vu')
  await userEvent.click(await screen.findByRole('button', { name: 'Xếp lớp cho An' }))
  await userEvent.click(await screen.findByRole('radio', { name: /Lớp A1/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận xếp lớp' }))
  expect(await screen.findByText('Không còn trong danh sách chờ xếp lớp')).toBeInTheDocument()
})
