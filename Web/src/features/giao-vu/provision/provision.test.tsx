import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { apiError, auth, json, renderAt } from '../../../testUtils'

// FR-CLS-08, D-206: màn nhập học viên trường liên kết.
const B = '/api/admin/student-accounts'
const until = `${new Date().getFullYear() + 1}-06-30`
const page = (data: unknown[]) => json(200, { data, nextCursor: null })
const cls = (o = {}) => ({ id: 5, courseId: 3, courseTitle: 'IELTS Foundation', name: 'Lớp A1', startsOn: '2026-12-01', endsOn: '2027-02-01', mode: 'ONLINE', capacity: 25, status: 'OPEN', activeMembers: 18, teacher: null, ...o })
const summary = (o = {}) => ({ total: 2, created: 1, reused: 0, unchanged: 0, errors: 1, placed: 1, credentials: 1, ...o })
const ok = (o = {}) => ({ row: 1, username: 'lan', email: 'lan@truong.vn', fullName: 'Bé Lan', status: 'NEW', access: 'CREATED', placement: 'PLACE', credential: 'TEMP_PASSWORD', tempPassword: null, error: null, ...o })
const bad = { row: 2, username: 'x', email: 'x@truong.vn', fullName: '', status: 'ERROR', access: null, placement: null, credential: null, tempPassword: null, error: 'Tài khoản mới cần họ và tên' }

type Handler = (body: unknown) => Response
// Như mockApi nhưng để nguyên FormData (tải file Excel).
function stub(handlers: Record<string, Handler>, perms = ['class.manage', 'student.provision']) {
  const calls: string[] = []
  const all: Record<string, Handler> = {
    '/api/auth/refresh': () => json(200, { ...auth, user: { ...auth.user, role: 'TRAINING_MANAGER' } }),
    '/api/me/permissions': () => json(200, { permissions: perms }),
    [`${B}/courses`]: () =>
      json(200, [
        { id: 3, title: 'IELTS Foundation', deliveryMode: 'CLASS_BASED' },
        { id: 4, title: 'Tự học giao tiếp', deliveryMode: 'SELF_PACED' },
      ]),
    '/api/admin/classes?status=OPEN&courseId=3&limit=100': () => page([cls(), cls({ id: 6, name: 'Lớp đầy', activeMembers: 25 })]),
    ...handlers,
  }
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    calls.push(url)
    const b = init?.body
    if (all[url]) return all[url](b instanceof FormData ? b : b ? JSON.parse(String(b)) : undefined)
    return json(404)
  })
  return calls
}

async function fillSettings() {
  await userEvent.selectOptions(await screen.findByLabelText('Khóa học'), '3')
  await userEvent.type(screen.getByLabelText('Học đến hết ngày'), until)
}
const EMAIL = 'Email (không bắt buộc)'
async function addStudent(username: string, email: string, name: string) {
  await userEvent.click(screen.getByRole('button', { name: 'Thêm từng học viên' }))
  await userEvent.type(screen.getByLabelText('Tên đăng nhập'), username)
  if (email) await userEvent.type(screen.getByLabelText(EMAIL), email)
  await userEvent.type(screen.getByLabelText('Họ và tên'), name)
  await userEvent.click(screen.getByRole('button', { name: 'Thêm vào danh sách' }))
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('thiếu student.provision: chặn tại chỗ, không gọi API nhập học viên', async () => {
  const calls = stub({}, ['class.manage'])
  renderAt('/giao-vu/nhap-hoc-vien')
  expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  expect(calls.some((c) => c.startsWith(B))).toBe(false)
})

test('có student.provision: mục Nhập học viên hiện trong khu giáo vụ và đang được chọn', async () => {
  stub({})
  renderAt('/giao-vu/nhap-hoc-vien')
  const links = await within(await screen.findByRole('navigation', { name: 'Điều hướng giáo vụ' })).findAllByRole('link')
  expect(links.find((a) => a.getAttribute('aria-current') === 'page')?.textContent).toBe('Nhập học viên')
})

test('kiểm tra trước khi ghi: thiếu thông tin báo tại ô; danh sách có lỗi thì chưa cho tạo ở chế độ mặc định', async () => {
  const checks: unknown[] = []
  stub({
    [`${B}/check`]: (b) => {
      checks.push(b)
      return json(200, { summary: summary(), rows: [ok(), bad], batchError: null, written: false })
    },
  })
  renderAt('/giao-vu/nhap-hoc-vien')
  await userEvent.click(await screen.findByRole('button', { name: 'Kiểm tra danh sách' }))
  expect(await screen.findByText('Chọn khóa học', { selector: 'p' })).toBeInTheDocument()
  expect(screen.getByText('Chọn hạn học')).toBeInTheDocument()
  expect(screen.getByText('Thêm ít nhất một học viên')).toBeInTheDocument()
  expect(checks).toHaveLength(0)

  await fillSettings()
  expect(await screen.findByRole('option', { name: /Lớp đầy/ })).toBeDisabled()
  await userEvent.selectOptions(screen.getByLabelText('Xếp vào lớp (không bắt buộc)'), '5')
  await userEvent.click(screen.getByRole('radio', { name: /Cấp mật khẩu tạm/ }))
  await addStudent('lan', 'sai-email', 'Bé Lan')
  expect(await screen.findByText('Email không hợp lệ')).toBeInTheDocument()
  await userEvent.clear(screen.getByLabelText(EMAIL))
  await userEvent.type(screen.getByLabelText(EMAIL), 'lan@truong.vn')
  await userEvent.click(screen.getByRole('button', { name: 'Thêm vào danh sách' }))
  await userEvent.type(screen.getByLabelText('Tên đăng nhập'), 'x')
  await userEvent.click(screen.getByRole('button', { name: 'Thêm vào danh sách' }))
  expect(await screen.findByText(/^Tên đăng nhập gồm 3–30 ký tự/)).toBeInTheDocument()
  await userEvent.type(screen.getByLabelText('Tên đăng nhập'), 'yz')
  await userEvent.click(screen.getByRole('button', { name: 'Thêm vào danh sách' }))

  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra danh sách' }))
  expect(await screen.findByText('Tài khoản mới cần họ và tên')).toBeInTheDocument()
  expect(checks[0]).toEqual({
    courseId: 3,
    accessUntil: until,
    classId: 5,
    delivery: 'TEMP_PASSWORD',
    mode: 'ALL_OR_NOTHING',
    reissuePending: false,
    rows: [
      { row: 1, username: 'lan', email: 'lan@truong.vn', fullName: 'Bé Lan', dateOfBirth: '' },
      { row: 2, username: 'xyz', email: '', fullName: '', dateOfBirth: '' },
    ],
  })
  expect(screen.getByText('Cấp khóa · Xếp vào lớp · Cấp mật khẩu tạm')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Tạo tài khoản và cấp khóa' })).toBeDisabled()

  // Bỏ dòng lỗi: danh sách đổi nên phải kiểm lại.
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ dòng 2' }))
  expect(screen.queryByRole('button', { name: 'Tạo tài khoản và cấp khóa' })).not.toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Kiểm tra danh sách' })).toBeInTheDocument()
})

test('tạo xong: mật khẩu tạm hiện một lần, tải CSV, rời đi khi chưa tải thì được nhắc', async () => {
  const writes: unknown[] = []
  stub({
    [`${B}/check`]: () => json(200, { summary: summary({ total: 1, errors: 0 }), rows: [ok()], batchError: null, written: false }),
    [B]: (b) => {
      writes.push(b)
      return json(201, { summary: summary({ total: 1, errors: 0 }), rows: [ok({ tempPassword: 'Kp7xQm2vRt' })], batchError: null, written: true })
    },
  })
  const createUrl = vi.fn(() => 'blob:x')
  URL.createObjectURL = createUrl
  URL.revokeObjectURL = vi.fn()
  renderAt('/giao-vu/nhap-hoc-vien')
  await fillSettings()
  await userEvent.selectOptions(await screen.findByLabelText('Xếp vào lớp (không bắt buộc)'), '5')
  await userEvent.click(screen.getByRole('radio', { name: /Cấp mật khẩu tạm/ }))
  await addStudent('lan', 'lan@truong.vn', 'Bé Lan')
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra danh sách' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Tạo tài khoản và cấp khóa' }))

  const dialog = await screen.findByRole('alertdialog')
  expect(within(dialog).getByText('Xếp 1 học viên vào lớp Lớp A1')).toBeInTheDocument()
  expect(within(dialog).getByText('Cấp mật khẩu tạm cho 1 học viên')).toBeInTheDocument()
  await userEvent.click(within(dialog).getByRole('button', { name: 'Xác nhận tạo' }))

  expect(await screen.findByText('Đã cấp xong cho 1 học viên')).toBeInTheDocument()
  expect(screen.getByText('Kp7xQm2vRt')).toBeInTheDocument()
  expect(writes).toHaveLength(1)

  await userEvent.click(screen.getByRole('button', { name: 'Nhập danh sách khác' }))
  expect(await screen.findByRole('heading', { name: 'Chưa tải mật khẩu tạm' })).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Tải danh sách' }))
  expect(createUrl).toHaveBeenCalledTimes(1)
  await userEvent.click(screen.getByRole('button', { name: 'Nhập danh sách khác' }))
  expect(await screen.findByRole('button', { name: 'Kiểm tra danh sách' })).toBeInTheDocument()
  expect(screen.queryByText('Kp7xQm2vRt')).not.toBeInTheDocument()
})

test('đọc file Excel: dòng theo số dòng trong file, cảnh báo hiện ra; file quá 2 MB không gửi', async () => {
  const calls = stub({
    [`${B}/preview`]: (b) => {
      expect((b as FormData).get('file')).toBeInstanceOf(File)
      return json(200, {
        rows: [
          { row: 2, username: 'an', email: 'an@truong.vn', fullName: 'Nguyễn An', dateOfBirth: '2012-03-04' },
          { row: 3, username: 'binh', email: null, fullName: 'Trần Bình', dateOfBirth: null },
        ],
        warnings: ['Bỏ qua 1 dòng trống'],
      })
    },
  })
  renderAt('/giao-vu/nhap-hoc-vien')
  const input = await screen.findByLabelText('File Excel danh sách học viên')
  await userEvent.upload(input, new File([new Uint8Array(3 * 1024 * 1024)], 'lon.xlsx'))
  expect(await screen.findByText('File lớn hơn 2 MB. Hãy chia danh sách thành nhiều file.')).toBeInTheDocument()
  expect(calls.some((c) => c === `${B}/preview`)).toBe(false)

  await userEvent.upload(input, new File(['x'], 'lop-6a.xlsx'))
  expect(await screen.findByText('Đã đọc 2 học viên từ file lop-6a.xlsx.')).toBeInTheDocument()
  expect(screen.getByText('Bỏ qua 1 dòng trống')).toBeInTheDocument()
  expect(screen.getByText('Nguyễn An')).toBeInTheDocument()
  expect(screen.getByText('04/03/2012')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: '2. Danh sách học viên (2/500)' })).toBeInTheDocument()
})

test('lỗi cả lô và lỗi theo ô từ máy chủ; ghi bị từ chối vì dữ liệu đổi thì báo chưa ghi gì', async () => {
  let mode: 'field' | 'batch' | 'ok' = 'field'
  stub({
    [`${B}/check`]: () =>
      mode === 'field'
        ? apiError(400, 'Dữ liệu không hợp lệ', { classId: 'Lớp đã đóng' })
        : mode === 'batch'
          ? json(200, { summary: summary({ total: 1, errors: 0 }), rows: [ok()], batchError: 'Lớp Lớp A1 còn 0 chỗ, cần xếp 1 học viên', written: false })
          : json(200, { summary: summary({ total: 1, errors: 0 }), rows: [ok()], batchError: null, written: false }),
    [B]: () => json(200, { summary: summary({ total: 1, errors: 1, created: 0 }), rows: [{ ...bad, row: 1 }], batchError: null, written: false }),
  })
  renderAt('/giao-vu/nhap-hoc-vien')
  await fillSettings()
  await userEvent.selectOptions(await screen.findByLabelText('Xếp vào lớp (không bắt buộc)'), '5')
  await addStudent('lan', 'lan@truong.vn', 'Bé Lan')
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra danh sách' }))
  expect(await screen.findByText('Lớp đã đóng')).toBeInTheDocument()

  mode = 'batch'
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra danh sách' }))
  expect(await screen.findByText('Lớp Lớp A1 còn 0 chỗ, cần xếp 1 học viên')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Tạo tài khoản và cấp khóa' })).toBeDisabled()

  mode = 'ok'
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra lại' }))
  await waitFor(() => expect(screen.getByRole('button', { name: 'Tạo tài khoản và cấp khóa' })).toBeEnabled())
  await userEvent.click(screen.getByRole('button', { name: 'Tạo tài khoản và cấp khóa' }))
  await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Xác nhận tạo' }))
  expect(await screen.findByText(/Dữ liệu đã thay đổi từ lần kiểm trước nên chưa ghi gì/)).toBeInTheDocument()
  expect(screen.getByText('Tài khoản mới cần họ và tên')).toBeInTheDocument()
})

test('D-208: cấp lại mật khẩu tạm theo tên đăng nhập, mật khẩu hiện một lần', async () => {
  const bodies: unknown[] = []
  stub({
    [`${B}/reset-password`]: (b) => {
      bodies.push(b)
      return (b as { username: string }).username === 'khongco'
        ? apiError(404, 'Không tìm thấy học viên có tên đăng nhập này')
        : json(200, { username: 'lan', displayName: 'Bé Lan', tempPassword: 'Kp7xQm2vRt', expiresAt: `${until}T00:00:00Z` })
    },
  })
  renderAt('/giao-vu/nhap-hoc-vien')
  const btn = await screen.findByRole('button', { name: 'Cấp mật khẩu tạm' })
  await userEvent.click(btn)
  expect(await screen.findByText('Nhập tên đăng nhập của học viên')).toBeInTheDocument()
  expect(bodies).toHaveLength(0)

  await userEvent.type(screen.getByLabelText('Tên đăng nhập của học viên'), 'khongco')
  await userEvent.click(btn)
  expect(await screen.findByText('Không tìm thấy học viên có tên đăng nhập này')).toBeInTheDocument()

  await userEvent.clear(screen.getByLabelText('Tên đăng nhập của học viên'))
  await userEvent.type(screen.getByLabelText('Tên đăng nhập của học viên'), 'lan')
  await userEvent.click(btn)
  expect(await screen.findByText('Kp7xQm2vRt')).toBeInTheDocument()
  expect(bodies).toEqual([{ username: 'khongco' }, { username: 'lan' }])
})
