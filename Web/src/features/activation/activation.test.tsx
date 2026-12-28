import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'

const P = '/api/activation-links/tok'
const preview = { productName: 'IELTS Foundation', productType: 'COURSE', accessDays: 90, aiQuota: 5 }
const login = () => setAccessToken('t')

test('khách: nút đăng nhập quay lại link', async () => {
  mockApi({ [P]: () => json(200, preview) })
  renderAt('/activate/tok')
  const a = await screen.findByRole('link', { name: 'Đăng nhập để kích hoạt' })
  expect(a).toHaveAttribute('href', '/dang-nhap?next=%2Factivate%2Ftok')
})

test('đã đăng nhập: kích hoạt thành công', async () => {
  login()
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me': () => json(200, { displayName: 'Lan', emailVerified: true }),
    [P]: () => json(200, preview),
    [P + '/redeem']: () => json(200, { productName: 'IELTS Foundation', expiresAt: '2027-03-31T17:00:00Z' }),
  })
  renderAt('/activate/tok')
  await userEvent.click(await screen.findByRole('button', { name: 'Kích hoạt' }))
  expect(await screen.findByText('Khóa học đã được mở')).toBeInTheDocument()
  expect(screen.getByText(/hết hạn ngày 31\/3\/2027/)).toBeInTheDocument() // hạn loại trừ 00:00 1/4 giờ VN
})

test('email chưa xác thực: hiện nút gửi lại', async () => {
  login()
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me': () => json(200, { displayName: 'Lan', emailVerified: false }),
    [P]: () => json(200, preview),
  })
  renderAt('/activate/tok')
  // nút gửi lại chỉ nằm ở dải nhắc của AppShell, thẻ trang không lặp lại
  expect(await screen.findByText('Xác thực email để kích hoạt')).toBeInTheDocument()
  expect(await screen.findByRole('button', { name: 'Gửi lại email' })).toBeInTheDocument()
})

test.each([
  [404, 'activation_link_invalid', 'Link không hợp lệ hoặc đã hết hạn'],
  [409, 'activation_link_exhausted', 'Link đã hết lượt dùng'],
  [409, 'activation_link_already_used', 'Bạn đã dùng link này rồi'],
])('lỗi %s %s', async (status, code, title) => {
  login()
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me': () => json(200, { displayName: 'Lan', emailVerified: true }),
    [P]: () => json(200, preview),
    [P + '/redeem']: () => json(status, { error: { code, message: 'x' } }),
  })
  renderAt('/activate/tok')
  await userEvent.click(await screen.findByRole('button', { name: 'Kích hoạt' }))
  expect(await screen.findByText(title)).toBeInTheDocument()
})

test('link sai: 404 ở preview', async () => {
  mockApi({ [P]: () => apiError(404, 'x') })
  renderAt('/activate/tok')
  expect(await screen.findByText('Link không hợp lệ hoặc đã hết hạn')).toBeInTheDocument()
})
