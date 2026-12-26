import { screen } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

const stats = { xp: 1240, streakCurrent: 12, streakBest: 20, lastActiveDate: null, title: 'Tự tin', nextTitle: null, nextTitleXp: null, activeToday: false, weekDays: [] }

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

// HV-GAME-02, 04: chuỗi ngày và XP thấy được ở mọi màn học viên, không chỉ trang chủ.
test('màn học viên khác trang chủ có chip chuỗi ngày và XP dẫn tới trang tương ứng', async () => {
  mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/me/stats': () => json(200, stats) })
  renderAt('/cai-dat')
  const streak = await screen.findByRole('link', { name: 'Chuỗi 12 ngày, hôm nay chưa học' })
  expect(streak).toHaveAttribute('href', '/chuoi-hoc')
  expect(screen.getByRole('link', { name: 'Tự tin, 1.240 XP' })).toHaveAttribute('href', '/ho-so')
})

test('không tải được chỉ số thì không hiện chip, trang vẫn dùng được', async () => {
  mockApi({ '/api/auth/refresh': () => json(200, auth) })
  renderAt('/cai-dat')
  await new Promise((r) => setTimeout(r, 100))
  expect(screen.queryByRole('link', { name: /Chuỗi \d+ ngày/ })).not.toBeInTheDocument()
})
