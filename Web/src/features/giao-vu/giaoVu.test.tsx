import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'

const page = (data: unknown[]) => json(200, { data, nextCursor: null })
const cls = (o = {}) => ({ id: 5, courseId: 3, courseTitle: 'IELTS Foundation', name: 'Lớp A1', startsOn: '2026-12-01', endsOn: '2027-02-01', mode: 'ONLINE', capacity: 25, status: 'OPEN', activeMembers: 18, teacher: { userId: 7, displayName: 'Cô Hoa' }, ...o })
const courses = [{ id: 3, title: 'IELTS Foundation', slug: 'f', status: 'PUBLISHED' }]
const detail = (o = {}) => ({
  info: cls(o),
  staff: [
    { id: 1, userId: 7, displayName: 'Cô Hoa', role: 'TEACHER', assignedFrom: '2026-11-01', assignedTo: null, active: true },
    { id: 2, userId: 8, displayName: 'Thầy Nam', role: 'ASSISTANT', assignedFrom: '2026-11-01', assignedTo: null, active: true },
  ],
  members: [
    { userId: 20, displayName: 'Bé Lan', email: 'lan@x.vn', status: 'ACTIVE' },
    { userId: 21, displayName: 'Bé Cũ', email: 'cu@x.vn', status: 'WITHDRAWN' },
  ],
})
const base = (perms: string[] = ['class.manage']) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: perms }), '/api/admin/classes/courses': () => json(200, courses) })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('thiếu class.manage: bị chặn, không gọi API lớp', async () => {
  const calls = mockApi(base(['order.view']))
  renderAt('/giao-vu')
  expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  expect(calls.some((c) => c.startsWith('/api/admin/classes'))).toBe(false)
})

test('chờ xếp lớp: lớp đầy không chọn được, xếp lớp gửi đúng, lý do từ chối hiện ra', async () => {
  let rejected = true
  const posts: string[] = []
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?limit=20&page=1': () => page([{ enrollmentId: 1, userId: 20, displayName: 'Bé Lan', email: 'lan@x.vn', courseId: 3, courseTitle: 'IELTS Foundation', purchasedAt: '2026-11-20T03:00:00Z' }]),
    '/api/admin/classes?status=OPEN&courseId=3&limit=100': () => page([cls(), cls({ id: 6, name: 'Lớp đầy', activeMembers: 25 })]),
    '/api/admin/classes?status=CLOSED&courseId=3&limit=20': () => page([cls({ id: 9, name: 'Lớp cũ', status: 'CLOSED' })]),
    '/api/admin/classes/5/members': (b) => {
      posts.push(JSON.stringify(b))
      return rejected ? json(409, { error: { code: 'not_enrolled', message: 'Học viên chưa mua khóa này hoặc khóa đã hết hạn' } }) : json(201, {})
    },
  })
  renderAt('/giao-vu')
  await userEvent.click(await screen.findByRole('button', { name: 'Xếp lớp cho Bé Lan' }))
  expect(await screen.findByRole('radio', { name: /Lớp đầy/ })).toBeDisabled()
  expect(await screen.findByText('Lớp không thể chọn')).toBeInTheDocument()
  expect(screen.getByText('Lớp cũ')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('radio', { name: /Lớp A1/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận xếp lớp' }))
  expect(await screen.findByText('Xếp lớp bị từ chối')).toBeInTheDocument()
  expect(screen.getByText('Học viên chưa mua khóa này hoặc khóa đã hết hạn')).toBeInTheDocument()
  rejected = false
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận xếp lớp' }))
  await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument())
  expect(posts).toEqual(['{"userId":20}', '{"userId":20}'])
})

test('danh sách lớp: tab Đã đóng gửi status, Đủ sĩ số hiện nhãn', async () => {
  const calls = mockApi({
    ...base(),
    '/api/admin/classes?status=OPEN&limit=20&page=1': () => page([cls({ activeMembers: 25 })]),
    '/api/admin/classes?status=CLOSED&limit=20&page=1': () => page([cls({ name: 'Lớp cũ', status: 'CLOSED' })]),
  })
  renderAt('/giao-vu/lop')
  expect(await screen.findByText('Đủ sĩ số')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Đã đóng' }))
  expect(await screen.findByText('Lớp cũ')).toBeInTheDocument()
  expect(calls).toContain('/api/admin/classes?status=CLOSED&limit=20&page=1')
})

test('tạo lớp: validate phía client, lỗi field của máy chủ hiện dưới ô', async () => {
  mockApi({
    ...base(),
    '/api/admin/classes': () => apiError(400, 'Dữ liệu không hợp lệ', { name: 'Tên lớp tối đa 150 ký tự' }),
  })
  renderAt('/giao-vu/lop/moi')
  expect(within(await screen.findByRole('group', { name: 'Hình thức' })).getAllByRole('radio').map((r) => r.closest('label')?.textContent)).toEqual(['Trực tuyến', 'Tại lớp'])
  await userEvent.click(await screen.findByRole('button', { name: 'Lưu lớp' }))
  expect(await screen.findByText('Vui lòng chọn khóa học')).toBeInTheDocument()
  expect(screen.getByText('Tên lớp là bắt buộc')).toBeInTheDocument()
  await userEvent.selectOptions(screen.getByLabelText('Khóa học'), '3')
  await userEvent.type(screen.getByLabelText('Tên lớp'), 'Lớp B')
  await userEvent.type(screen.getByLabelText('Ngày bắt đầu'), '2026-12-10')
  await userEvent.type(screen.getByLabelText('Ngày kết thúc'), '2026-12-01')
  await userEvent.type(screen.getByLabelText('Sĩ số tối đa'), '20')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu lớp' }))
  expect(await screen.findByText('Ngày kết thúc phải từ ngày bắt đầu')).toBeInTheDocument()
  await userEvent.clear(screen.getByLabelText('Ngày kết thúc'))
  await userEvent.type(screen.getByLabelText('Ngày kết thúc'), '2027-01-01')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu lớp' }))
  expect(await screen.findByText('Tên lớp tối đa 150 ký tự')).toBeInTheDocument()
})

test('chi tiết lớp: chỉ học viên đang học, rút có xác nhận, đóng lớp gọi close', async () => {
  const sent: string[] = []
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, detail()),
    '/api/admin/classes/5/members/20': (_b, init) => {
      sent.push(String(init?.method))
      return json(200, {})
    },
    '/api/admin/classes/5/close': () => {
      sent.push('close')
      return json(200, cls({ status: 'CLOSED' }))
    },
  })
  renderAt('/giao-vu/lop/5')
  expect(await screen.findByText('Bé Lan')).toBeInTheDocument()
  expect(screen.queryByText('Bé Cũ')).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Thao tác Bé Lan' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Rút khỏi lớp' }))
  await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Rút học viên' }))
  await waitFor(() => expect(sent).toEqual(['DELETE']))
  await userEvent.click(screen.getByRole('button', { name: 'Đóng lớp' }))
  expect(screen.getByText(/chuyển sang trạng thái Đã học xong/)).toBeInTheDocument()
  await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Đóng lớp' }))
  await waitFor(() => expect(sent).toContain('close'))
})

test('lịch sử học viên hiện người thực hiện', async () => {
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, detail()),
    '/api/admin/classes/students/20/history': () => json(200, [{ classId: 5, className: 'Lớp A1', status: 'ACTIVE', joinedAt: '2026-11-21T03:00:00Z', leftAt: null, joinedByName: 'Giáo vụ Mai', leftByName: null }]),
  })
  renderAt('/giao-vu/lop/5?mo=lich-su&hv=20')
  expect(await screen.findByText(/Người xếp vào: Giáo vụ Mai/)).toBeInTheDocument()
  expect(screen.getByText(/Người chuyển đi\/rút: —/)).toBeInTheDocument()
})

test('phân công: đổi giáo viên chính cần xác nhận kèm cảnh báo, thu hồi trợ giảng báo lỗi teacher_required', async () => {
  const bodies: string[] = []
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, detail()),
    '/api/admin/classes/staff-candidates?role=TEACHER': () => json(200, [{ userId: 9, displayName: 'Thầy Minh', email: 'm@x.vn' }]),
    '/api/admin/classes/staff-candidates?role=ASSISTANT': () => json(200, []),
    '/api/admin/classes/5/teacher': (b) => {
      bodies.push(JSON.stringify(b))
      return json(200, {})
    },
    '/api/admin/classes/5/staff/2': () => json(409, { error: { code: 'teacher_required', message: 'Lớp cần ít nhất một trợ giảng' } }),
  })
  renderAt('/giao-vu/lop/5?mo=phan-cong')
  await screen.findByRole('table', { name: 'Đang phụ trách' })
  await screen.findByRole('option', { name: /Thầy Minh/ })
  await userEvent.click(screen.getAllByRole('button', { name: 'Lưu phân công' })[0])
  expect(await screen.findByText('Vui lòng chọn người phụ trách')).toBeInTheDocument()
  await userEvent.selectOptions(screen.getAllByLabelText('Giáo viên')[0], '9')
  const from = screen.getAllByLabelText('Bắt đầu')[0]
  await userEvent.type(from, '2099-01-01')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu phân công' }))
  expect(await screen.findByText('Giáo viên chính phải bắt đầu phụ trách từ hôm nay trở về trước')).toBeInTheDocument()
  expect(screen.queryByText(/người cũ mất quyền/)).not.toBeInTheDocument()
  await userEvent.clear(from)
  await userEvent.click(screen.getByRole('button', { name: 'Lưu phân công' }))
  expect(await screen.findByText(/người cũ mất quyền/)).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Xác nhận thay đổi' }))
  await waitFor(() => expect(bodies).toEqual(['{"userId":9}']))
  await userEvent.click(screen.getByRole('button', { name: 'Thao tác Thầy Nam' }))
  await userEvent.click(screen.getByRole('menuitem', { name: 'Thu hồi' }))
  await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Thu hồi' }))
  expect(await screen.findByText('Lớp cần ít nhất một trợ giảng')).toBeInTheDocument()
})

test('kèm 1-1: trùng giờ hiện buổi trùng', async () => {
  mockApi({
    ...base(),
    '/api/classes/5': () => json(200, detail()),
    '/api/admin/classes/5/tutoring': () =>
      json(409, { error: { code: 'session_overlap', message: 'Trùng giờ với buổi khác', details: { conflictSessionId: 9, className: 'Lớp B2', startsAt: '2026-12-02T02:00:00Z', endsAt: '2026-12-02T03:00:00Z' } } }),
  })
  renderAt('/giao-vu/lop/5?mo=kem')
  await screen.findByRole('option', { name: 'Bé Lan' })
  await userEvent.selectOptions(screen.getByLabelText('Học viên'), '20')
  await userEvent.selectOptions(screen.getByLabelText('Trợ giảng'), '8')
  await userEvent.type(screen.getByLabelText('Ngày'), '2026-12-02')
  await userEvent.type(screen.getByLabelText('Giờ bắt đầu'), '09:00')
  await userEvent.type(screen.getByLabelText('Giờ kết thúc'), '10:00')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu buổi kèm' }))
  expect(await screen.findByText(/Trùng giờ với buổi khác/)).toBeInTheDocument()
  expect(screen.getByText(/Trùng với buổi của lớp Lớp B2/)).toBeInTheDocument()
})

test('lịch: nhãn Đã đổi, Đã hủy, Đã điểm danh', async () => {
  const day = new Date()
  const iso = (h: number) => new Date(day.getFullYear(), day.getMonth(), day.getDate(), h).toISOString()
  const item = (o = {}) => ({ id: 1, classId: 5, className: 'Lớp A1', courseTitle: 'IELTS Foundation', kind: 'GROUP', mode: 'ONLINE', startsAt: iso(9), endsAt: iso(10), meetingUrl: null, taughtByName: 'Cô Hoa', status: 'SCHEDULED', marked: false, ...o })
  mockApi({
    ...base(),
    '/api/admin/classes?status=OPEN&limit=100': () => page([cls()]),
    // Mọi tuần đều trả cùng dữ liệu: chỉ kiểm nhãn hiển thị.
  })
  const f = globalThis.fetch
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) =>
    url.startsWith('/api/admin/classes/schedule?')
      ? json(200, [item({ changed: true, previousStartsAt: iso(8) }), item({ id: 2, status: 'CANCELLED' }), item({ id: 3, marked: true })])
      : f(url, init),
  )
  renderAt('/giao-vu/lich')
  expect(await screen.findByText(/^Đã đổi/)).toBeInTheDocument()
  expect(screen.getByText('Đã hủy')).toBeInTheDocument()
  expect(screen.getByText('Đã điểm danh')).toBeInTheDocument()
})

test('lịch: lọc theo giáo viên và đánh dấu buổi trùng giờ cùng giáo viên', async () => {
  const day = new Date()
  const iso = (h: number, m = 0) => new Date(day.getFullYear(), day.getMonth(), day.getDate(), h, m).toISOString()
  const item = (o = {}) => ({ id: 1, classId: 5, className: 'Lớp A1', courseTitle: 'IELTS Foundation', kind: 'GROUP', mode: 'ONLINE', startsAt: iso(9), endsAt: iso(10), meetingUrl: null, taughtBy: 7, taughtByName: 'Cô Hoa', status: 'SCHEDULED', marked: false, ...o })
  mockApi({ ...base(), '/api/admin/classes?status=OPEN&limit=100': () => page([cls()]) })
  const f = globalThis.fetch
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) =>
    url.startsWith('/api/admin/classes/schedule?')
      ? json(200, [
          item(),
          item({ id: 2, classId: 6, className: 'Lớp B2', startsAt: iso(9, 30), endsAt: iso(10, 30) }),
          item({ id: 3, classId: 7, className: 'Lớp C3', taughtBy: 8, taughtByName: 'Thầy Nam', startsAt: iso(14), endsAt: iso(15) }),
        ])
      : f(url, init),
  )
  const router = renderAt('/giao-vu/lich')
  expect(await screen.findByText(/Có 2 buổi trùng giờ cùng giáo viên/)).toBeInTheDocument()
  expect(screen.getAllByText('Trùng giờ GV')).toHaveLength(2)
  await userEvent.selectOptions(screen.getByLabelText('Giáo viên'), '8')
  await waitFor(() => expect(screen.queryByRole('link', { name: 'Lớp A1' })).not.toBeInTheDocument())
  expect(screen.getByRole('link', { name: 'Lớp C3' })).toBeInTheDocument()
  expect(router.state.location.search).toContain('gv=8')
})

test('ngưỡng tụt lại: nhãn theo đơn vị, lưu gửi PUT', async () => {
  const puts: string[] = []
  mockApi({
    ...base(),
    '/api/admin/classes/courses/3/lag-thresholds': (b, init) => {
      if (init?.method === 'PUT') {
        puts.push(JSON.stringify(b))
        return json(200, b)
      }
      return json(200, { overdueAssignments: 3, absences: 3, unitsBehind: 1, minAvgPercent: 50 })
    },
  })
  renderAt('/giao-vu/nguong')
  await screen.findByRole('option', { name: 'IELTS Foundation' })
  await userEvent.selectOptions(screen.getByLabelText('Khóa học'), '3')
  const abs = await screen.findByLabelText('Số buổi vắng')
  expect(screen.getByLabelText('Số bài quá hạn chưa nộp')).toHaveValue(3)
  expect(screen.getByLabelText('Số unit chậm hơn lớp')).toBeInTheDocument()
  await userEvent.clear(abs)
  await userEvent.type(abs, '4')
  await userEvent.clear(screen.getByLabelText('Điểm TB dưới (%)'))
  await userEvent.type(screen.getByLabelText('Điểm TB dưới (%)'), '120')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu ngưỡng' }))
  expect(await screen.findByText('Giá trị từ 0 đến 100')).toBeInTheDocument()
  await userEvent.clear(screen.getByLabelText('Điểm TB dưới (%)'))
  await userEvent.type(screen.getByLabelText('Điểm TB dưới (%)'), '60')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu ngưỡng' }))
  await waitFor(() => expect(puts).toEqual(['{"overdueAssignments":3,"absences":4,"unitsBehind":1,"minAvgPercent":60}']))
})

const settingsApi = (puts: string[], reply?: () => Response) => ({
  ...base(),
  '/api/admin/classes/settings': (b: unknown, init?: RequestInit) => {
    if (init?.method === 'PUT') {
      puts.push(JSON.stringify(b))
      return reply ? reply() : json(200, b)
    }
    return json(200, { reminderMinutes: 120, assignmentReminderHours: 24 })
  },
})

test('cài đặt nhắc: tải giá trị, đổi giờ sang phút gửi đúng số', async () => {
  const puts: string[] = []
  mockApi(settingsApi(puts))
  renderAt('/giao-vu/cai-dat')
  const v = await screen.findByLabelText('Nhắc buổi học trước')
  expect(v).toHaveValue(2)
  expect(screen.getByLabelText('Đơn vị')).toHaveValue('h')
  expect(screen.getByLabelText('Nhắc hạn nộp bài giao trước (giờ)')).toHaveValue(24)
  await userEvent.clear(v)
  await userEvent.type(v, '3')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  expect(await screen.findByText('Đã lưu cài đặt.')).toBeInTheDocument()
  expect(puts).toEqual(['{"reminderMinutes":180,"assignmentReminderHours":24,"allowReassignCompleted":false}'])
  await userEvent.selectOptions(screen.getByLabelText('Đơn vị'), 'm')
  await userEvent.clear(v)
  await userEvent.type(v, '45')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  await waitFor(() => expect(puts[1]).toBe('{"reminderMinutes":45,"assignmentReminderHours":24,"allowReassignCompleted":false}'))
})

test('cài đặt xếp lại học viên đã học xong: bật rồi lưu gửi đúng cờ', async () => {
  const puts: string[] = []
  mockApi(settingsApi(puts))
  renderAt('/giao-vu/cai-dat')
  const box = await screen.findByLabelText('Cho xếp lại học viên đã học xong')
  expect(box).not.toBeChecked()
  expect(screen.getByText(/hiện lại ở Chờ xếp lớp và được xếp vào lớp mới/)).toBeInTheDocument()
  await userEvent.click(box)
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  await waitFor(() => expect(puts).toEqual(['{"reminderMinutes":120,"assignmentReminderHours":24,"allowReassignCompleted":true}']))
})

test('chờ xếp lớp: hiện nhãn lớp đã học xong khi có', async () => {
  mockApi({
    ...base(),
    '/api/admin/classes/waiting?limit=20&page=1': () =>
      page([
        { enrollmentId: 1, userId: 20, displayName: 'Bé Lan', email: 'lan@x.vn', courseId: 3, courseTitle: 'IELTS Foundation', purchasedAt: '2026-11-20T03:00:00Z', completedClassName: 'Lớp A1' },
        { enrollmentId: 2, userId: 21, displayName: 'Bé Mai', email: 'mai@x.vn', courseId: 3, courseTitle: 'IELTS Foundation', purchasedAt: '2026-11-21T03:00:00Z', completedClassName: null },
      ]),
  })
  renderAt('/giao-vu')
  expect(await screen.findByText('Đã học xong lớp Lớp A1')).toBeInTheDocument()
  expect(screen.getAllByText(/Đã học xong lớp/)).toHaveLength(1)
})

test('cài đặt nhắc: chặn ngoài giới hạn, không gọi PUT', async () => {
  const puts: string[] = []
  mockApi(settingsApi(puts))
  renderAt('/giao-vu/cai-dat')
  const v = await screen.findByLabelText('Nhắc buổi học trước')
  await userEvent.clear(v)
  await userEvent.type(v, '169') // 169 giờ > 7 ngày
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  expect(await screen.findByText('Nhắc buổi học từ 5 phút đến 7 ngày')).toBeInTheDocument()
  await userEvent.selectOptions(screen.getByLabelText('Đơn vị'), 'm')
  await userEvent.clear(v)
  await userEvent.type(v, '4')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  await screen.findByText('Nhắc buổi học từ 5 phút đến 7 ngày')
  await userEvent.clear(screen.getByLabelText('Nhắc hạn nộp bài giao trước (giờ)'))
  await userEvent.type(screen.getByLabelText('Nhắc hạn nộp bài giao trước (giờ)'), '721')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  expect(await screen.findByText('Giờ từ 1 đến 720')).toBeInTheDocument()
  expect(puts).toEqual([])
})

test('cài đặt nhắc: lỗi validation_failed của backend hiện dưới ô', async () => {
  const puts: string[] = []
  mockApi(settingsApi(puts, () => apiError(400, 'Dữ liệu không hợp lệ', { reminderMinutes: 'Tối thiểu 5 phút' })))
  renderAt('/giao-vu/cai-dat')
  await screen.findByLabelText('Nhắc buổi học trước')
  await userEvent.click(screen.getByRole('button', { name: 'Lưu cài đặt' }))
  expect(await screen.findByText('Tối thiểu 5 phút')).toBeInTheDocument()
})

test('cài đặt nhắc: thiếu class.manage bị chặn, không gọi API', async () => {
  const calls = mockApi(base(['order.view']))
  renderAt('/giao-vu/cai-dat')
  expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  expect(calls.some((c) => c.includes('/settings'))).toBe(false)
})

test('lịch: tham số URL sai định dạng được bỏ, không gửi NaN lên máy chủ', async () => {
  const calls = mockApi({ ...base(), '/api/admin/classes?status=OPEN&limit=100': () => page([]) })
  const f = globalThis.fetch
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => (url.startsWith('/api/admin/classes/schedule?') ? (calls.push(url), json(200, [])) : f(url, init)))
  const router = renderAt('/giao-vu/lich?tuan=abc&courseId=x&classId=-1')
  await screen.findByText('Tuần này chưa có buổi học nào.')
  expect(calls.filter((c) => c.includes('schedule')).every((c) => !c.includes('NaN') && !c.includes('courseId') && !c.includes('classId'))).toBe(true)
  await waitFor(() => expect(router.state.location.search).toBe(''))
})
