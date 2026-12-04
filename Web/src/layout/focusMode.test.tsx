import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../lib/api'
import { auth, json, mockApi, renderAt } from '../testUtils'
import { isSfxMuted, setSfxAvailable, setSfxMuted } from '../features/practice/sfx'
import { isFocusRoute } from './quickSettings'

// D-190: màn làm bài ẩn thanh tab mobile và banner email; công tắc âm thanh nằm trong Cài đặt nhanh.
const wire = () => mockApi({
  '/api/auth/refresh': () => json(200, auth),
  '/api/me': () => json(200, { displayName: 'Lan', emailVerified: false }),
})
const tabBar = () => screen.getByRole('navigation', { name: 'Điều hướng chính' }).closest('aside')!

describe('isFocusRoute', () => {
  test.each(['/bai-tap/7', '/ielts/7', '/viet/3', '/noi/3', '/bai-tap/luyen-them/4'])('%s là màn làm bài', (p) => expect(isFocusRoute(p)).toBe(true))
  test.each(['/bai-tap', '/bai-tap/7/ket-qua/9', '/bai-giang', '/'])('%s không phải', (p) => expect(isFocusRoute(p)).toBe(false))
})

describe('khung AppShell ở màn làm bài', () => {
  beforeEach(() => setAccessToken('t'))
  afterEach(() => { setSfxAvailable(false); setSfxMuted(false) })

  test('màn làm bài: ẩn thanh tab mobile và banner xác thực email', async () => {
    wire()
    renderAt('/bai-tap/7')
    await waitFor(() => expect(tabBar()).toHaveClass('hidden', 'md:flex'))
    await new Promise((r) => setTimeout(r, 50))
    expect(screen.queryByText(/Xác thực email để bảo vệ/)).not.toBeInTheDocument()
  })

  test('màn khác (danh sách bài tập): giữ thanh tab và banner', async () => {
    wire()
    renderAt('/bai-tap')
    expect(await screen.findByText(/Xác thực email để bảo vệ/)).toBeInTheDocument()
    expect(tabBar()).not.toHaveClass('hidden')
  })

  test('công tắc âm thanh hiệu ứng trong Cài đặt nhanh: chỉ hiện khi bài cho phép, bật/tắt lưu vào sfx', async () => {
    wire()
    renderAt('/bai-tap/7')
    await userEvent.click(within(await screen.findByRole('navigation', { name: 'Điều hướng chính' })).getByRole('button', { name: /Cài đặt/ }))
    await screen.findByText('Nunito')
    expect(screen.queryByRole('switch', { name: 'Âm thanh hiệu ứng' })).not.toBeInTheDocument()
    act(() => setSfxAvailable(true))
    const sw = await screen.findByRole('switch', { name: 'Âm thanh hiệu ứng' })
    expect(sw).toHaveAttribute('aria-checked', 'true')
    await userEvent.click(sw)
    expect(isSfxMuted()).toBe(true)
    expect(sw).toHaveAttribute('aria-checked', 'false')
  })
})
