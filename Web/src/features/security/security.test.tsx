import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ApiError, setAccessToken } from '../../lib/api'
import { rateLimitMessage, waitText } from '../../auth/formErrors'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'
import { describeDevice } from './api'

const CHROME_WIN = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36'
const SAFARI_IOS = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1'
const sessions = [
  { id: 10, deviceLabel: CHROME_WIN, createdAt: '2026-12-10T02:00:00Z', expiresAt: '2027-01-10T02:00:00Z', current: true },
  { id: 11, deviceLabel: SAFARI_IOS, createdAt: '2026-12-01T09:30:00Z', expiresAt: '2027-01-01T09:30:00Z', current: false },
]
const limited = (seconds: number) =>
  json(429, { error: { code: 'rate_limited', message: 'Quá nhiều yêu cầu', details: { retryAfterSeconds: seconds } } })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('nhãn thiết bị và thời gian chờ dễ đọc', () => {
  expect(describeDevice(CHROME_WIN)).toBe('Chrome · Windows')
  expect(describeDevice(SAFARI_IOS)).toBe('Safari · iOS')
  expect(describeDevice(null)).toBe('Thiết bị không rõ')
  expect(waitText(30)).toBe('30 giây')
  expect(waitText(61)).toBe('2 phút')
  expect(rateLimitMessage(new ApiError(429, 'rate_limited', 'x', { retryAfterSeconds: 900 }))).toBe(
    'Bạn đã thử quá nhiều lần. Vui lòng thử lại sau 15 phút.',
  )
  expect(rateLimitMessage(new ApiError(400, 'x', 'y'))).toBeNull()
})

test('đăng nhập bị chặn vì thử quá nhiều thì báo thời gian chờ', async () => {
  mockApi({ '/api/auth/login': () => limited(600) })
  renderAt('/dang-nhap')
  await userEvent.type(await screen.findByLabelText('Tên đăng nhập hoặc email'), 'lan@example.com')
  await userEvent.type(screen.getByLabelText('Mật khẩu'), 'sai-mat-khau')
  await userEvent.click(screen.getByRole('button', { name: 'Đăng nhập' }))
  expect(await screen.findByText('Bạn đã thử quá nhiều lần. Vui lòng thử lại sau 10 phút.')).toBeInTheDocument()
})

test('hồ sơ có link tới bảo mật; danh sách thiết bị đánh dấu thiết bị này', async () => {
  mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/auth/sessions': () => json(200, sessions) })
  renderAt('/ho-so/bao-mat')
  const list = await screen.findByRole('region', { name: 'Thiết bị đang đăng nhập' })
  expect(await within(list).findByText('Chrome · Windows')).toBeInTheDocument()
  expect(within(list).getByText('Thiết bị này')).toBeInTheDocument()
  // Thiết bị đang dùng không có nút đăng xuất riêng; thiết bị kia có.
  expect(within(list).getAllByRole('button', { name: /^Đăng xuất Safari · iOS/ })).toHaveLength(1)
  expect(within(list).queryByRole('button', { name: /^Đăng xuất Chrome/ })).not.toBeInTheDocument()
})

test('đăng xuất một thiết bị gọi DELETE rồi tải lại danh sách', async () => {
  let current = sessions
  const methods: string[] = []
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/auth/sessions': () => json(200, current),
    '/api/auth/sessions/11': (_b, init) => {
      methods.push(init?.method ?? 'GET')
      current = sessions.slice(0, 1)
      return json(204)
    },
  })
  renderAt('/ho-so/bao-mat')
  await userEvent.click(await screen.findByRole('button', { name: /^Đăng xuất Safari · iOS/ }))
  await waitFor(() => expect(screen.queryByText('Safari · iOS')).not.toBeInTheDocument())
  expect(methods).toEqual(['DELETE'])
})

test('đăng xuất tất cả: hỏi xác nhận, gọi API rồi về trang đăng nhập', async () => {
  const calls = mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/auth/sessions': () => json(200, sessions),
    '/api/auth/sessions/revoke-all': () => json(204),
    '/api/auth/logout': () => json(204),
  })
  const router = renderAt('/ho-so/bao-mat')
  await userEvent.click(await screen.findByRole('button', { name: 'Đăng xuất tất cả thiết bị' }))
  const dialog = screen.getByRole('alertdialog', { name: 'Đăng xuất tất cả thiết bị?' })
  await userEvent.click(within(dialog).getByRole('button', { name: 'Đăng xuất tất cả' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/dang-nhap'))
  expect(calls).toContain('/api/auth/sessions/revoke-all')
})

test('đổi mật khẩu: kiểm tra phía client, lỗi mật khẩu hiện tại gắn đúng ô, thành công báo đã đăng xuất thiết bị khác', async () => {
  const bodies: unknown[] = []
  let attempt = 0
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/auth/sessions': () => json(200, sessions),
    '/api/auth/password': (body) => {
      bodies.push(body)
      attempt++
      return attempt === 1
        ? apiError(400, 'Dữ liệu không hợp lệ', { currentPassword: 'Mật khẩu hiện tại không đúng' })
        : json(200, { ...auth, accessToken: 't2' })
    },
  })
  renderAt('/ho-so/bao-mat')
  const form = await screen.findByRole('region', { name: 'Đổi mật khẩu' })
  await userEvent.type(within(form).getByLabelText('Mật khẩu hiện tại'), 'cu-12345')
  await userEvent.type(within(form).getByLabelText('Mật khẩu mới'), 'moi-12345')
  await userEvent.type(within(form).getByLabelText('Nhập lại mật khẩu mới'), 'khac-12345')
  await userEvent.click(within(form).getByRole('button', { name: 'Đổi mật khẩu' }))
  expect(await within(form).findByText('Mật khẩu nhập lại không khớp')).toBeInTheDocument()
  expect(bodies).toHaveLength(0)

  await userEvent.clear(within(form).getByLabelText('Nhập lại mật khẩu mới'))
  await userEvent.type(within(form).getByLabelText('Nhập lại mật khẩu mới'), 'moi-12345')
  await userEvent.click(within(form).getByRole('button', { name: 'Đổi mật khẩu' }))
  expect(await within(form).findByText('Mật khẩu hiện tại không đúng')).toBeInTheDocument()
  expect(bodies[0]).toEqual({ currentPassword: 'cu-12345', newPassword: 'moi-12345' })

  await userEvent.click(within(form).getByRole('button', { name: 'Đổi mật khẩu' }))
  expect(await within(form).findByText('Đã đổi mật khẩu. Các thiết bị khác đã được đăng xuất.')).toBeInTheDocument()
})

test('tài khoản Google chưa có mật khẩu thì hướng dẫn dùng Quên mật khẩu', async () => {
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/auth/sessions': () => json(200, sessions),
    '/api/auth/password': () => json(409, { error: { code: 'no_password', message: 'x' } }),
  })
  renderAt('/ho-so/bao-mat')
  const form = await screen.findByRole('region', { name: 'Đổi mật khẩu' })
  await userEvent.type(within(form).getByLabelText('Mật khẩu hiện tại'), 'cu-12345')
  await userEvent.type(within(form).getByLabelText('Mật khẩu mới'), 'moi-12345')
  await userEvent.type(within(form).getByLabelText('Nhập lại mật khẩu mới'), 'moi-12345')
  await userEvent.click(within(form).getByRole('button', { name: 'Đổi mật khẩu' }))
  expect(await within(form).findByRole('link', { name: 'Quên mật khẩu' })).toHaveAttribute('href', '/quen-mat-khau')
})
