import { screen, waitFor, within } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Biên của thẻ gợi ý: hạn mức 0, đúng 20%, pool lớn nhưng ví định kỳ hết, không có khóa.
const wallet = (quota: number, remaining: number, pool = 0) =>
  ({ pool, courses: [{ courseId: 7, courseTitle: 'IELTS', period: 'WEEK', quota, used: quota - remaining, remaining, resetsAt: '2026-12-07T17:00:00Z' }] })
const base = {
  '/api/auth/refresh': () => json(200, auth),
  '/api/me': () => json(200, { displayName: 'Lan' }),
  '/api/me/courses': () => json(200, [{ courseId: 7, slug: 'ielts-7', title: 'IELTS', targetType: 'IELTS', status: 'ACTIVE', expiresAt: null, lastActivityAt: null }]),
  '/api/me/courses/7/roadmap': () => json(200, { levels: [], resume: null }),
  '/api/me/today?courseId=7': () => json(200, { courseId: 7, doneCount: 0, total: 0, tasks: [] }),
}
const at = async (q: unknown) => {
  mockApi({ ...base, '/api/me/quota': () => json(200, q) })
  renderAt('/')
  return screen.findByRole('region', { name: 'Cam gợi ý' })
}

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('khóa hạn mức 0: không chia cho 0, không thanh tiến độ, không NaN/Infinity', async () => {
  const card = await at(wallet(0, 0, 5))
  await within(card).findByRole('link', { name: /Hỏi Cam/ })
  await waitFor(() => expect(screen.queryByText(/Đang tải/)).not.toBeInTheDocument())
  expect(within(card).queryByRole('progressbar')).not.toBeInTheDocument()
  expect(card.textContent).not.toMatch(/NaN|Infinity/)
})

test.each([
  [10, 2],
  [5, 1],
  [15, 3], // 15 * 0.2 = 3.0000000000000004 trong số thực
  [30, 6], // 30 * 0.2 = 6.000000000000001
])('hạn mức %i còn đúng %i (20%%): ẩn link mua thêm', async (quota, remaining) => {
  const card = await at(wallet(quota, remaining))
  expect(await within(card).findByText(`còn ${remaining} lượt`)).toBeInTheDocument()
  expect(within(card).queryByRole('link', { name: 'Mua thêm lượt' })).not.toBeInTheDocument()
})

test('dưới 20% một lượt: hiện link mua thêm', async () => {
  const card = await at(wallet(15, 2))
  expect(await within(card).findByRole('link', { name: 'Mua thêm lượt' })).toHaveAttribute('href', '/vi-luot/mua-them')
})

// PRD FR-AI-04: "hết cả hai (ví khóa và pool) thì mời mua thêm"; pool 50 vẫn chấm được nên chưa cần mời.
test('ví định kỳ hết nhưng pool còn nhiều: không mời mua thêm', async () => {
  const card = await at(wallet(10, 0, 50))
  expect(await within(card).findByText(/\+50 lượt mua thêm/)).toBeInTheDocument()
  expect(within(card).queryByRole('link', { name: 'Mua thêm lượt' })).not.toBeInTheDocument()
})

test('không có khóa: không hiện thẻ gợi ý dù có pool', async () => {
  mockApi({ ...base, '/api/me/courses': () => json(200, []), '/api/me/quota': () => json(200, { pool: 9, courses: [] }) })
  renderAt('/')
  await screen.findByRole('heading', { name: 'Xin chào, Lan!' })
  await waitFor(() => expect(screen.queryByRole('region', { name: 'Cam gợi ý' })).not.toBeInTheDocument())
  expect(screen.queryByRole('link', { name: 'Mua thêm lượt' })).not.toBeInTheDocument()
})
