import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'

vi.mock('qrcode', () => ({ default: { toDataURL: vi.fn(async () => 'data:image/png;base64,AAAA') } }))

const ref = (id: number, title: string) => ({ id, slug: `k${id}`, title })
const offer = { id: 6, included: [ref(1, 'Nền tảng')], choices: [ref(2, 'Viết'), ref(3, 'Nói')], choiceMax: 1 }
const pending = {
  code: 'ORD-ABC123',
  status: 'PENDING',
  totalVnd: 1,
  expiresAt: new Date(Date.now() + 60_000).toISOString(),
  items: [{ productId: 6, name: 'Gói', priceVnd: 1, course: ref(7, 'IELTS'), bonusCourses: [ref(1, 'Nền tảng'), ref(2, 'Viết')] }],
  payment: { qrContent: 'x', expiresAt: new Date(Date.now() + 60_000).toISOString(), simulatable: false },
}
const base = {
  '/api/auth/refresh': () => json(200, auth),
  '/api/me': () => json(200, { id: 1, email: 'a@b.c', emailVerified: true, role: 'STUDENT', displayName: 'A', selfLevel: null }),
  '/api/me/courses': () => json(200, []),
  '/api/catalog/courses/ielts': () => json(200, { slug: 'ielts', title: 'IELTS', products: [{ id: 6, name: 'Gói', priceVnd: 1, accessDays: 30 }] }),
  '/api/products': () => json(200, [offer]),
  '/api/orders/ORD-ABC123': () => json(200, pending),
}
const pay = () => screen.getByRole('button', { name: 'Tạo đơn và thanh toán' })

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('chọn khóa tặng rồi gửi kèm đơn; trang đơn ghi khóa mở kèm', async () => {
  let body: unknown
  mockApi({ ...base, '/api/orders': (b) => ((body = b), json(201, pending)) })
  renderAt('/thanh-toan?khoa=ielts')
  expect(await screen.findByText('Mở sẵn: Nền tảng')).toBeInTheDocument()
  expect(screen.getByText('Không đổi được sau khi mua.')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('checkbox', { name: 'Viết' }))
  expect(screen.getByRole('checkbox', { name: 'Nói' })).toBeDisabled()
  await userEvent.click(pay())
  await waitFor(() => expect(body).toEqual({ productIds: [6], bonusChoices: { 6: [2] } }))
  expect(await screen.findByText('Nền tảng, Viết')).toBeInTheDocument()
})

test('chưa chọn đủ thì hỏi lại; lỗi máy chủ hiện ra', async () => {
  let calls = 0
  mockApi({ ...base, '/api/orders': () => (calls++, apiError(400, 'Gói này không cho chọn khóa đó')) })
  renderAt('/thanh-toan?khoa=ielts')
  await screen.findByRole('checkbox', { name: 'Viết' })
  await userEvent.click(pay())
  const ask = screen.getByRole('alertdialog')
  expect(calls).toBe(0)
  await userEvent.click(within(ask).getByRole('button', { name: 'Vẫn thanh toán' }))
  expect(await screen.findByText('Gói này không cho chọn khóa đó')).toBeInTheDocument()
  expect(calls).toBe(1)
})

test('khóa đang có vô thời hạn không chọn được', async () => {
  mockApi({ ...base, '/api/me/courses': () => json(200, [{ courseId: 2, slug: 'k2', status: 'ACTIVE', expiresAt: null }]) })
  renderAt('/thanh-toan?khoa=ielts')
  await waitFor(() => expect(screen.getByRole('checkbox', { name: /Viết/ })).toBeDisabled())
})

test('không tải được khóa mở kèm thì chưa cho tạo đơn', async () => {
  mockApi({ ...base, '/api/products': () => apiError(500, 'x') })
  renderAt('/thanh-toan?khoa=ielts')
  expect(await screen.findByText('Không tải được khóa mở kèm.', {}, { timeout: 5000 })).toBeInTheDocument()
  expect(pay()).toBeDisabled()
})
