import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Tester: /gia-han/:slug (FR-COM-06, D-33). expiresAt null = khóa không giới hạn (EntitlementGranter giữ null khi gia hạn).
const DAY = 86_400_000
const detail = { courseId: 7, slug: 'ae1', title: 'Academic English 1', products: [{ id: 2, name: '6 tháng', priceVnd: 2400000, accessDays: 180 }, { id: 1, name: '3 tháng', priceVnd: 1500000, accessDays: 90 }] }
const mine = (expiresAt: string | null, status = 'ACTIVE') => [{ courseId: 7, slug: 'ae1', title: 'Academic English 1', status, expiresAt }]
const base = (list: unknown, extra = {}) => ({
  '/api/auth/refresh': () => json(200, auth),
  '/api/me': () => json(200, { displayName: 'Lan' }),
  '/api/catalog/courses/ae1': () => json(200, detail),
  '/api/products': () => json(200, []),
  '/api/me/courses': () => json(200, list),
  ...extra,
})

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('khóa không giới hạn (expiresAt null): không cho tạo đơn gia hạn, không hiện ngày hết hạn mới giả', async () => {
  const calls = mockApi(base(mine(null)))
  renderAt('/gia-han/ae1')
  expect(await screen.findByRole('heading', { name: /Gia hạn|gia hạn/ })).toBeInTheDocument()
  expect(screen.queryByText('Ngày hết hạn mới')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Tiếp tục thanh toán' })).not.toBeInTheDocument()
  expect(calls).not.toContain('/api/orders')
})

test('còn hạn: ngày mới = hạn cũ + số ngày gói, gói ngắn nhất chọn sẵn; bấm hai lần chỉ một đơn, cùng Idempotency-Key', async () => {
  const old = new Date(Date.now() + 10 * DAY)
  const keys: string[] = []
  const bodies: unknown[] = []
  let release: () => void = () => {}
  const gate = new Promise<void>((r) => (release = r))
  mockApi(base(mine(old.toISOString()), {
    '/api/orders': async (b: unknown, init?: RequestInit) => {
      bodies.push(b)
      keys.push(new Headers(init?.headers).get('Idempotency-Key') ?? '')
      await gate
      return json(201, { code: 'ORD9', status: 'PENDING', totalVnd: 1500000, payment: { qrContent: 'x', expiresAt: '2026-12-01T00:00:00Z', simulatable: false } })
    },
  }))
  const r = renderAt('/gia-han/ae1')
  const fmt = (d: Date) => d.toLocaleDateString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' })
  expect(await screen.findByRole('radio', { name: /90 ngày|3 tháng/ })).toBeChecked()
  expect(screen.getByText(fmt(new Date(old.getTime() + 90 * DAY)))).toBeInTheDocument()
  const btn = screen.getByRole('button', { name: 'Tiếp tục thanh toán' })
  await userEvent.click(btn)
  await userEvent.click(btn)
  release()
  await vi.waitFor(() => expect(r.state.location.pathname).toBe('/don-hang/ORD9'))
  expect(bodies).toEqual([{ productIds: [1] }])
  expect(keys[0]).toMatch(/[0-9a-f-]{36}/)
})

test('slug không tồn tại (404): báo không tìm thấy, không mời Thử lại', async () => {
  mockApi(base(mine(null), { '/api/catalog/courses/khong-co': () => json(404, { error: { code: 'course_not_found', message: 'x' } }) }))
  renderAt('/gia-han/khong-co')
  expect(await screen.findByText(/Không tìm thấy|Chưa gia hạn được/)).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Thử lại' })).not.toBeInTheDocument()
})
