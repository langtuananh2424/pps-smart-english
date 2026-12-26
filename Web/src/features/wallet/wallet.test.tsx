import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const base = { '/api/auth/refresh': () => json(200, auth), '/api/me': () => json(200, { displayName: 'Lan' }) }
const quota = (pool: number, remaining: number) => ({
  pool, courses: [{ courseId: 1, courseTitle: 'IELTS 1', period: 'WEEK', quota: 20, used: 20 - remaining, remaining, resetsAt: '2026-12-07T17:00:00Z' }],
})

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('ví: số lượt, pool, link lịch sử', async () => {
  mockApi({ ...base, '/api/me/quota': () => json(200, quota(5, 12)) })
  renderAt('/vi-luot')
  expect(await screen.findByText('Còn 12/20 lượt tuần này')).toBeInTheDocument()
  expect(screen.getByText('Lượt mua thêm: 5')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Xem lịch sử' })).toHaveAttribute('href', '/vi-luot/lich-su')
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

test('ví: hết lượt hiện hộp mời mua', async () => {
  mockApi({ ...base, '/api/me/quota': () => json(200, quota(0, 0)) })
  renderAt('/vi-luot')
  expect(await screen.findByText('Bạn đã dùng hết lượt')).toBeInTheDocument()
})

test('mua thêm: giá từ API, tạo đơn rồi sang đơn hàng', async () => {
  const calls = mockApi({
    ...base,
    '/api/products': () => json(200, [
      { id: 1, type: 'LEVEL', name: 'Khóa', priceVnd: 1, accessDays: 90, aiQuota: null },
      { id: 9, type: 'AI_ADDON', name: '20 lượt', priceVnd: 50000, accessDays: null, aiQuota: 20 },
    ]),
    '/api/orders': () => json(201, { code: 'ORD1', status: 'PENDING', totalVnd: 50000, payment: { qrContent: 'x', expiresAt: '2026-12-01T00:00:00Z', simulatable: false } }),
  })
  const r = renderAt('/vi-luot/mua-them')
  await userEvent.click(await screen.findByRole('radio', { name: /20/ }))
  expect(screen.getByText('50.000 ₫')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Tiếp tục thanh toán' }))
  await vi.waitFor(() => expect(r.state.location.pathname).toBe('/don-hang/ORD1'))
  expect(calls).toContain('/api/orders')
})

test('lịch sử: rỗng và có dòng', async () => {
  mockApi({ ...base, '/api/me/quota/history?limit=20': () => json(200, { data: [], nextCursor: null }) })
  renderAt('/vi-luot/lich-su')
  expect(await screen.findByText('Chưa dùng lượt nào')).toBeInTheDocument()
})

test('lịch sử: hiện số lượt âm/dương', async () => {
  mockApi({ ...base, '/api/me/quota/history?limit=20': () => json(200, { data: [
    { id: 2, at: '2026-11-30T03:00:00Z', reason: 'REFUND', label: 'Hoàn lượt', source: 'PERIODIC', delta: 2, courseId: 1, courseTitle: 'IELTS 1' },
    { id: 1, at: '2026-11-29T03:00:00Z', reason: 'GRADING', label: 'Chấm bài viết', source: 'POOL', delta: -3, courseId: null, courseTitle: null },
  ], nextCursor: null }) })
  renderAt('/vi-luot/lich-su')
  expect(await screen.findByText('+2 lượt')).toBeInTheDocument()
  expect(screen.getByText('−3 lượt')).toBeInTheDocument()
})
