import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'

const me = (hasPassword = true) => ({ id: 1, displayName: 'Lan', username: 'lan.anh', email: 'lan@example.com', emailVerified: true, hasPassword })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

async function openDialog() {
  const region = await screen.findByRole('region', { name: 'Xóa tài khoản' })
  const open = within(region).getByRole('button', { name: 'Xóa tài khoản' })
  await vi.waitFor(() => expect(open).toBeEnabled())
  await userEvent.click(open)
  return screen.findByRole('alertdialog', { name: 'Xóa tài khoản?' })
}

test('nút xóa chỉ bật khi gõ đúng email; xóa xong đăng xuất và báo ở trang đăng nhập', async () => {
  const bodies: unknown[] = []
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/auth/sessions': () => json(200, []),
    '/api/me': () => json(200, me()),
    '/api/auth/account/delete': (b) => {
      bodies.push(b)
      return new Response(null, { status: 204 })
    },
    '/api/auth/logout': () => new Response(null, { status: 204 }),
  })
  const router = renderAt('/ho-so/bao-mat')
  const dialog = await openDialog()
  const submit = within(dialog).getByRole('button', { name: 'Xóa tài khoản' })
  expect(submit).toBeDisabled()
  await userEvent.type(within(dialog).getByLabelText('Nhập tên đăng nhập lan.anh để xác nhận'), 'LAN.ANH')
  await userEvent.type(within(dialog).getByLabelText('Mật khẩu'), 'mat-khau-cu')
  expect(submit).toBeEnabled()
  await userEvent.click(submit)
  expect(await screen.findByText(/Tài khoản của bạn đã được xóa/)).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/dang-nhap')
  expect(bodies).toEqual([{ confirmIdentifier: 'LAN.ANH', password: 'mat-khau-cu' }])
})

test('sai mật khẩu thì báo ngay ở ô mật khẩu và vẫn đăng nhập', async () => {
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/auth/sessions': () => json(200, []),
    '/api/me': () => json(200, me()),
    '/api/auth/account/delete': () =>
      apiError(400, 'Dữ liệu không hợp lệ', { password: 'Mật khẩu không đúng' }),
  })
  const router = renderAt('/ho-so/bao-mat')
  const dialog = await openDialog()
  await userEvent.type(within(dialog).getByLabelText('Nhập tên đăng nhập lan.anh để xác nhận'), 'lan.anh')
  await userEvent.type(within(dialog).getByLabelText('Mật khẩu'), 'sai')
  await userEvent.click(within(dialog).getByRole('button', { name: 'Xóa tài khoản' }))
  expect(await within(dialog).findByText('Mật khẩu không đúng')).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/ho-so/bao-mat')
})

test('tài khoản chỉ đăng nhập Google không hỏi mật khẩu', async () => {
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/auth/sessions': () => json(200, []),
    '/api/me': () => json(200, me(false)),
      })
  renderAt('/ho-so/bao-mat')
  const dialog = await openDialog()
  expect(within(dialog).queryByLabelText('Mật khẩu')).not.toBeInTheDocument()
})
