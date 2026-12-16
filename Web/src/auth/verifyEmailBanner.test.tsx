import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../lib/api'
import { json, mockApi } from '../testUtils'
import { VerifyEmailBanner } from './VerifyEmailBanner'

const show = () => {
  setAccessToken('t')
  mockApi({ '/api/me': () => json(200, { displayName: 'Lan', emailVerified: false }) })
  return render(<QueryClientProvider client={new QueryClient()}><VerifyEmailBanner /></QueryClientProvider>)
}

beforeEach(() => localStorage.clear())

test('bấm Đóng: ẩn banner và lần mở sau vẫn ẩn (trong 7 ngày)', async () => {
  const first = show()
  await userEvent.click(await screen.findByRole('button', { name: 'Đóng thông báo' }))
  expect(screen.queryByText(/Xác thực email/)).not.toBeInTheDocument()
  first.unmount()
  show()
  await new Promise((r) => setTimeout(r, 50))
  expect(screen.queryByText(/Xác thực email/)).not.toBeInTheDocument()
})

test('đóng đã quá 7 ngày: banner hiện lại', async () => {
  localStorage.setItem('pps-verify-banner-closed', String(Date.now() - 8 * 24 * 3600 * 1000))
  show()
  expect(await screen.findByText(/Xác thực email/)).toBeInTheDocument()
})

test('D-208: tài khoản không có email thì không nhắc xác thực', async () => {
  setAccessToken('t')
  mockApi({ '/api/me': () => json(200, { displayName: 'Lan', email: null, emailVerified: false }) })
  render(<QueryClientProvider client={new QueryClient()}><VerifyEmailBanner /></QueryClientProvider>)
  await new Promise((r) => setTimeout(r, 50))
  expect(screen.queryByText(/Xác thực email/)).not.toBeInTheDocument()
})
