import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const sessions = [{ id: 10, deviceLabel: 'Chrome trên Windows', createdAt: '2026-12-01T08:00:00Z', current: true }]
const base = (permissions: string[]) => ({
  '/api/auth/refresh': () => json(200, auth),
  '/api/me/permissions': () => json(200, { permissions }),
  '/api/auth/sessions': () => json(200, sessions),
})

beforeEach(() => setAccessToken(null))

describe('bảo mật tài khoản của nhân sự (FR-AUTH-02)', () => {
  test('giáo viên mở từ chân thanh điều hướng, ở lại khu giảng dạy', async () => {
    mockApi({ ...base(['class.teach']), '/api/teaching/classes': () => json(200, []) })
    const router = renderAt('/giang-day')
    await screen.findByRole('heading', { name: 'Lớp của tôi' })
    await userEvent.click(screen.getByRole('button', { name: /Lan/ }))
    await userEvent.click(await screen.findByRole('menuitem', { name: 'Bảo mật' }))
    expect(await screen.findByRole('heading', { name: 'Bảo mật tài khoản', level: 1 })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/giang-day/bao-mat')
    expect(screen.getByLabelText('Mật khẩu hiện tại')).toBeInTheDocument()
    expect(await screen.findByText('Thiết bị này')).toBeInTheDocument()
  })

  test('admin có trang riêng trong khu quản trị', async () => {
    mockApi(base(['audit.view']))
    renderAt('/quan-tri/bao-mat')
    expect(await screen.findByRole('heading', { name: 'Bảo mật tài khoản', level: 1 })).toBeInTheDocument()
    const nav = screen.getByRole('navigation', { name: 'Điều hướng quản trị' })
    expect(within(nav).queryByRole('link', { name: 'Bảo mật' })).toBeNull() // nằm trong menu tài khoản ở chân, không lẫn vào menu
  })

  test('học viên gõ thẳng URL khu nhân sự bị chặn', async () => {
    mockApi(base(['learn.access']))
    renderAt('/giang-day/bao-mat')
    expect(await screen.findByRole('heading', { name: 'Không có quyền truy cập' })).toBeInTheDocument()
  })
})
