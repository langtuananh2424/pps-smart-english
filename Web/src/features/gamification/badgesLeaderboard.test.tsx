import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { AuthProvider } from '../../auth/AuthContext'
import { makeQueryClient } from '../../lib/queryClient'
import { auth, json, mockApi } from '../../testUtils'
import type { MeStats } from '../home/types'
import { BadgeCelebration, Celebrations } from './BadgeCelebration'
import { BadgesCard } from './Badges'
import type { Badge, Badges } from './badgeData'
import type { Leaderboard } from './leaderboard'
import { LeaderboardPage } from './LeaderboardPage'

// HV-GAME-07 (huy hiệu), HV-GAME-08 / HV-RET-08 (bảng xếp hạng XP tuần), FR-RET-02.
const stats: MeStats = {
  xp: 740, streakCurrent: 3, streakBest: 7, lastActiveDate: '2026-12-15', title: 'Tự tin', titleXp: 500,
  nextTitle: 'Chuyên gia', nextTitleXp: 2000, activeToday: true, weekDays: [],
}
const badge = (over: Partial<Badge>): Badge => ({
  code: 'STREAK_7', name: 'Bền bỉ một tuần', description: 'Giữ chuỗi học 7 ngày liên tiếp.', metric: 'STREAK_BEST',
  threshold: 7, progress: 7, earned: true, earnedAt: '2026-12-15T02:00:00Z', seen: true, ...over,
})
const badges = (list: Badge[]): Badges => ({ badges: list, earnedCount: list.filter((b) => b.earned).length })

const wrap = (ui: React.ReactNode) => render(
  <QueryClientProvider client={makeQueryClient()}><MemoryRouter><AuthProvider>{ui}</AuthProvider></MemoryRouter></QueryClientProvider>,
)

describe('thẻ huy hiệu ở Hồ sơ', () => {
  test('đã đạt lên trước; chưa đạt hiện cách đạt và tiến độ', async () => {
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/badges': () => json(200, badges([
        badge({ code: 'STREAK_30', name: 'Tháng không nghỉ', description: 'Giữ chuỗi học 30 ngày.', threshold: 30, earned: false, earnedAt: null, seen: false }),
        badge({}),
      ])),
    })
    wrap(<BadgesCard />)
    expect(await screen.findByText('Đã đạt 1/2')).toBeInTheDocument()
    const items = screen.getAllByRole('listitem')
    expect(items[0]).toHaveTextContent('Bền bỉ một tuần')
    expect(items[0]).toHaveTextContent('Đã đạt')
    expect(items[1]).toHaveTextContent('Giữ chuỗi học 30 ngày.')
    expect(within(items[1]).getByRole('progressbar', { name: 'Tiến độ huy hiệu Tháng không nghỉ' })).toHaveAttribute('aria-valuenow', '23')
    expect(items[1]).toHaveTextContent('7/30 ngày')
    expect(screen.getByRole('link', { name: 'Xem bảng xếp hạng tuần' })).toHaveAttribute('href', '/bang-xep-hang')
  })
})

describe('chúc mừng huy hiệu mới', () => {
  beforeEach(() => localStorage.clear())

  test('báo huy hiệu chưa xem; đóng thì gửi đã xem và không báo lại', async () => {
    let seenCalls = 0
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/stats': () => json(200, stats),
      '/api/me/badges': () => json(200, badges([badge({ seen: false }), badge({ code: 'LESSON_1', name: 'Bài giảng đầu tiên', metric: 'LESSONS', seen: true })])),
      '/api/me/badges/seen': () => { seenCalls++; return json(204) },
    })
    wrap(<BadgeCelebration />)
    const dialog = await screen.findByRole('dialog', { name: 'Huy hiệu mới!' })
    expect(dialog).toHaveTextContent('Bền bỉ một tuần')
    expect(dialog).not.toHaveTextContent('Bài giảng đầu tiên')
    await userEvent.click(screen.getByRole('button', { name: 'Tuyệt quá' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await vi.waitFor(() => expect(seenCalls).toBe(1))
  })

  test('lưu đã xem lỗi vẫn đóng được hộp', async () => {
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/stats': () => json(200, stats),
      '/api/me/badges': () => json(200, badges([badge({ seen: false })])),
      '/api/me/badges/seen': () => json(500),
    })
    wrap(<BadgeCelebration />)
    await screen.findByRole('dialog')
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  test('nhiều huy hiệu: hiện 3 và báo số còn lại', async () => {
    const many = ['A', 'B', 'C', 'D', 'E'].map((c) => badge({ code: c, name: `Huy hiệu ${c}`, seen: false }))
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/stats': () => json(200, stats),
      '/api/me/badges': () => json(200, badges(many)),
    })
    wrap(<BadgeCelebration />)
    const dialog = await screen.findByRole('dialog', { name: '5 huy hiệu mới!' })
    expect(within(dialog).getAllByRole('listitem')).toHaveLength(3)
    expect(dialog).toHaveTextContent('Và 2 huy hiệu khác trong Hồ sơ.')
  })

  test('lên danh hiệu thì hộp danh hiệu đi trước, đóng rồi mới tới huy hiệu', async () => {
    localStorage.setItem('pps.title.seen.v1', JSON.stringify({ 1: { title: 'Tập sự', xp: 480 } }))
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/stats': () => json(200, stats),
      '/api/me/badges': () => json(200, badges([badge({ seen: false })])),
      '/api/me/badges/seen': () => json(204),
    })
    wrap(<Celebrations />)
    await screen.findByRole('dialog', { name: 'Lên danh hiệu mới!' })
    expect(screen.getAllByRole('dialog')).toHaveLength(1)
    await userEvent.click(screen.getByRole('button', { name: 'Học tiếp thôi' }))
    expect(await screen.findByRole('dialog', { name: 'Huy hiệu mới!' })).toBeInTheDocument()
  })
})

const board = (over: Partial<Leaderboard> = {}): Leaderboard => ({
  scope: 'ALL', classId: null, weekStart: '2026-12-14', weekEnd: '2026-12-20',
  entries: [
    { rank: 1, name: 'Minh', title: 'Chuyên gia', weekXp: 320, me: false },
    { rank: 1, name: 'Học viên ẩn danh', title: null, weekXp: 320, me: false },
    { rank: 3, name: 'Lan', title: 'Tự tin', weekXp: 150, me: true },
  ],
  me: { rank: 3, weekXp: 150, hidden: false },
  classes: [{ id: 7, name: 'Lớp tối T3' }],
  ...over,
})

describe('trang bảng xếp hạng', () => {
  test('toàn hệ thống: hạng bằng nhau, tên ẩn danh, đánh dấu dòng của mình', async () => {
    mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/me/leaderboard': () => json(200, board()) })
    wrap(<LeaderboardPage />)
    expect(await screen.findByText(/Tính XP từ 14\/12 đến 20\/12/)).toBeInTheDocument()
    const rows = within(screen.getByRole('list')).getAllByRole('listitem')
    expect(rows.map((r) => r.querySelector('span')?.textContent)).toEqual(['1', '1', '3'])
    expect(rows[1]).toHaveTextContent('Học viên ẩn danh')
    expect(rows[2]).toHaveAttribute('aria-current', 'true')
    expect(rows[2]).toHaveTextContent('(bạn)')
    expect(screen.queryByText(/Bạn đang đứng hạng/)).not.toBeInTheDocument()
  })

  test('chọn lớp thì đọc bảng của lớp; ngoài top vẫn thấy hạng mình', async () => {
    const calls = mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/leaderboard': () => json(200, board()),
      '/api/me/leaderboard?scope=CLASS&classId=7': () => json(200, board({
        scope: 'CLASS', classId: 7, entries: [{ rank: 1, name: 'Minh', title: 'Chuyên gia', weekXp: 320, me: false }],
        me: { rank: 4, weekXp: 40, hidden: false },
      })),
    })
    wrap(<LeaderboardPage />)
    await userEvent.click(await screen.findByRole('button', { name: 'Lớp tối T3' }))
    expect(await screen.findByText('Bạn đang đứng hạng 4 với 40 XP.')).toBeInTheDocument()
    expect(calls).toContain('/api/me/leaderboard?scope=CLASS&classId=7')
    expect(screen.getByRole('button', { name: 'Lớp tối T3' })).toHaveAttribute('aria-pressed', 'true')
  })

  test('chưa có XP tuần: nhắc học; bật ẩn tên thì gửi lựa chọn', async () => {
    let sent: unknown = null
    let hidden = false
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/leaderboard': () => json(200, board({ entries: [], classes: [], me: { rank: null, weekXp: 0, hidden } })),
      '/api/me/leaderboard/visibility': (body) => { sent = body; hidden = true; return json(204) },
    })
    wrap(<LeaderboardPage />)
    expect(await screen.findByText('Bạn chưa có XP tuần này. Học một bài để vào bảng nhé.')).toBeInTheDocument()
    expect(screen.queryByRole('group', { name: 'Phạm vi xếp hạng' })).not.toBeInTheDocument()
    const sw = screen.getByRole('switch', { name: 'Ẩn tên tôi trên bảng xếp hạng' })
    expect(sw).toHaveAttribute('aria-checked', 'false')
    await userEvent.click(sw)
    expect(sent).toEqual({ hidden: true })
    await vi.waitFor(() => expect(screen.getByRole('switch')).toHaveAttribute('aria-checked', 'true'))
  })
})
