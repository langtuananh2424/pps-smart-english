import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { passwordLevel } from '../auth/PasswordStrength'
import { setAccessToken } from '../lib/api'
import { auth, json, mockApi, renderAt } from '../testUtils'

// FR-AUTH-04, D-206: thiết lập tài khoản lần đầu cho học viên do giáo vụ cấp.
const pending = { ...auth, user: { ...auth.user, displayName: 'Bé Lan', setupRequired: true } }
const ready = { ...auth, accessToken: 't2', user: { ...auth.user, displayName: 'Bé Lan', setupRequired: false } }
const err = (status: number, code: string, message: string, details?: unknown) => json(status, { error: { code, message, details } })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('mật khẩu tạm: mọi trang chuyển về màn thiết lập; người dưới 18 cần phụ huynh tick; xong thì vào học', async () => {
  const bodies: unknown[] = []
  let sameAsTemp = true
  mockApi({
    '/api/auth/refresh': () => json(200, pending),
    '/api/auth/setup': (b) => {
      if (!b) return json(200, { username: 'be.lan', email: 'lan@truong.vn', displayName: 'Bé Lan', dateOfBirth: '2015-05-01', setupRequired: true })
      bodies.push(b)
      if (sameAsTemp) return err(400, 'validation_failed', 'Dữ liệu không hợp lệ', { newPassword: 'Mật khẩu mới phải khác mật khẩu tạm' })
      return json(200, ready)
    },
  })
  const router = renderAt('/ho-so')
  expect(await screen.findByRole('heading', { name: 'Chào Bé Lan!' })).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/thiet-lap-tai-khoan')
  expect(screen.getByText('be.lan')).toBeInTheDocument()
  expect(screen.getByText('lan@truong.vn')).toBeInTheDocument()
  expect(screen.getByLabelText('Ngày sinh')).toHaveValue('2015-05-01')

  await userEvent.type(screen.getByLabelText('Mật khẩu mới'), 'ngan')
  expect(screen.getByText('Độ mạnh: Yếu')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Lưu và vào học' }))
  expect(await screen.findByText('Mật khẩu tối thiểu 8 ký tự')).toBeInTheDocument()
  expect(screen.getByText('Cần phụ huynh đồng ý điều khoản dành cho người dưới 18 tuổi')).toBeInTheDocument()
  expect(bodies).toHaveLength(0)

  await userEvent.clear(screen.getByLabelText('Mật khẩu mới'))
  await userEvent.type(screen.getByLabelText('Mật khẩu mới'), 'Hoc-Tieng-Anh-2026')
  expect(screen.getByText('Độ mạnh: Mạnh')).toBeInTheDocument()
  await userEvent.type(screen.getByLabelText('Nhập lại mật khẩu'), 'Hoc-Tieng-Anh-2026')
  await userEvent.click(screen.getByRole('checkbox', { name: /Tôi là phụ huynh/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Lưu và vào học' }))
  expect(await screen.findByText('Mật khẩu mới phải khác mật khẩu tạm')).toBeInTheDocument()
  expect(bodies[0]).toEqual({ newPassword: 'Hoc-Tieng-Anh-2026', dateOfBirth: '2015-05-01', guardianConsent: true })

  sameAsTemp = false
  await userEvent.click(screen.getByRole('button', { name: 'Lưu và vào học' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/'))
})

test('trang đăng nhập cũng chuyển thẳng tới màn thiết lập khi phiên còn chờ', async () => {
  mockApi({
    '/api/auth/refresh': () => json(200, pending),
    '/api/auth/setup': () => json(200, { email: 'lan@truong.vn', displayName: 'Bé Lan', dateOfBirth: null, setupRequired: true }),
  })
  const router = renderAt('/dang-nhap')
  expect(await screen.findByRole('heading', { name: 'Chào Bé Lan!' })).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/thiet-lap-tai-khoan')
})

test('link mời: điền sẵn, gửi token trong body, xong thì đăng nhập luôn', async () => {
  const bodies: unknown[] = []
  mockApi({
    '/api/auth/setup/invite/info': (b) => {
      bodies.push(b)
      return json(200, { email: 'minh@truong.vn', displayName: 'Minh', dateOfBirth: '1990-01-01' })
    },
    '/api/auth/setup/invite': (b) => {
      bodies.push(b)
      return json(200, ready)
    },
  })
  const router = renderAt('/thiet-lap-tai-khoan?token=abc')
  expect(await screen.findByRole('heading', { name: 'Chào Minh!' })).toBeInTheDocument()
  await userEvent.type(screen.getByLabelText('Mật khẩu mới'), 'matkhau-rieng-1')
  await userEvent.type(screen.getByLabelText('Nhập lại mật khẩu'), 'matkhau-rieng-1')
  await userEvent.click(screen.getByRole('checkbox', { name: 'Tôi đồng ý với điều khoản sử dụng' }))
  await userEvent.click(screen.getByRole('button', { name: 'Lưu và vào học' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/'))
  expect(bodies).toEqual([
    { token: 'abc' },
    { token: 'abc', newPassword: 'matkhau-rieng-1', dateOfBirth: '1990-01-01', termsAccepted: true },
  ])
})

test('link mời hết hạn hoặc đã dùng: hướng dẫn liên hệ giáo vụ, không hiện form', async () => {
  mockApi({ '/api/auth/setup/invite/info': () => err(400, 'invalid_token', 'Liên kết không hợp lệ hoặc đã hết hạn') })
  renderAt('/thiet-lap-tai-khoan?token=cu')
  expect(await screen.findByRole('heading', { name: 'Link thiết lập không còn dùng được' })).toBeInTheDocument()
  expect(screen.getByText(/liên hệ giáo vụ/)).toBeInTheDocument()
  expect(screen.queryByLabelText('Mật khẩu mới')).not.toBeInTheDocument()
})

test('lỗi mạng khi tải thông tin: có nút Thử lại', async () => {
  let fail = true
  mockApi({
    '/api/auth/setup/invite/info': () => (fail ? json(503, {}) : json(200, { email: 'minh@truong.vn', displayName: 'Minh', dateOfBirth: null })),
  })
  renderAt('/thiet-lap-tai-khoan?token=abc')
  expect(await screen.findByRole('heading', { name: 'Chưa tải được thông tin tài khoản' })).toBeInTheDocument()
  fail = false
  await userEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
  expect(await screen.findByRole('heading', { name: 'Chào Minh!' })).toBeInTheDocument()
})

test('không có phiên và không có token: về đăng nhập, giữ đường quay lại', async () => {
  mockApi({})
  const router = renderAt('/thiet-lap-tai-khoan')
  await waitFor(() => expect(router.state.location.pathname).toBe('/dang-nhap'))
  expect(router.state.location.search).toBe('?next=%2Fthiet-lap-tai-khoan')
})

test('tài khoản đã thiết lập mở lại màn này thì về trang chủ', async () => {
  mockApi({ '/api/auth/refresh': () => json(200, auth) })
  const router = renderAt('/thiet-lap-tai-khoan')
  await waitFor(() => expect(router.state.location.pathname).toBe('/'))
})

test('độ mạnh mật khẩu', () => {
  expect(passwordLevel('abc12345')).toBe(1)
  expect(passwordLevel('abcdefgh')).toBe(0)
  expect(passwordLevel('Abcdefgh-2026')).toBe(2)
})
