import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { AuthProvider } from '../../auth/AuthContext'
import { setAccessToken } from '../../lib/api'
import { prefersReducedMotion } from '../../lib/motion'
import { makeQueryClient } from '../../lib/queryClient'
import { auth, json, mockApi } from '../../testUtils'
import type { MeStats } from '../home/types'
import { ResultView } from '../practice/ResultView'
import type { AttemptResult, Bank } from '../practice/types'
import { rememberStatsBefore } from './api'
import { CamMascot, CamRendererProvider, type CamRenderProps } from './cam/CamMascot'
import { CAM_MOODS } from './cam/moods'
import { titleProgress } from './level'
import { LevelUpCelebration } from './LevelUpCelebration'
import { TitleProgressView } from './TitleProgress'
import { XpEarnedView } from './XpEarned'

// HV-GAME (SRS FR-RET-02): danh hiệu, XP vừa nhận, Cam theo trạng thái.
const stats = (over: Partial<MeStats> = {}): MeStats => ({
  xp: 740, streakCurrent: 3, streakBest: 5, lastActiveDate: '2026-12-11', title: 'Tự tin', titleXp: 500,
  nextTitle: 'Chuyên gia', nextTitleXp: 2000, activeToday: false, weekDays: [], ...over,
})

const wrap = (ui: React.ReactNode) => (
  <QueryClientProvider client={makeQueryClient()}><MemoryRouter>{ui}</MemoryRouter></QueryClientProvider>
)

describe('thanh tiến độ danh hiệu', () => {
  test('tính từ mốc danh hiệu hiện tại, không từ 0', () => {
    expect(titleProgress(stats())).toEqual({ title: 'Tự tin', nextTitle: 'Chuyên gia', pct: 16, remaining: 1260 })
    expect(titleProgress(stats({ xp: 500 })).pct).toBe(0)
  })

  test('danh hiệu cao nhất: đầy thanh, không còn mốc kế', () => {
    expect(titleProgress(stats({ xp: 2400, title: 'Chuyên gia', titleXp: 2000, nextTitle: null, nextTitleXp: null })))
      .toEqual({ title: 'Chuyên gia', nextTitle: null, pct: 100, remaining: 0 })
  })

  test('máy chủ cũ chưa gửi titleXp thì tính từ 0', () => {
    expect(titleProgress(stats({ titleXp: undefined, xp: 1000 })).pct).toBe(50)
  })

  test('hiện danh hiệu, thanh tiến độ có nhãn và số XP còn thiếu', () => {
    render(<TitleProgressView stats={stats()} />)
    expect(screen.getByText('Tự tin')).toBeInTheDocument()
    const bar = screen.getByRole('progressbar', { name: 'Tiến độ tới danh hiệu Chuyên gia' })
    expect(bar).toHaveAttribute('aria-valuenow', '16')
    expect(screen.getByText('1.260 XP')).toBeInTheDocument()
  })
})

describe('XP vừa nhận', () => {
  const xp = { items: [{ source: 'EXERCISE', xp: 10 }, { source: 'EXERCISE_HIGH', xp: 10 }], total: 20, highScorePercent: 80 }

  test('liệt kê lý do, báo bắt đầu chuỗi khi trước lúc nộp hôm nay chưa học', () => {
    render(<XpEarnedView xp={xp} before={stats({ streakCurrent: 0 })} after={stats({ activeToday: true, streakCurrent: 1, xp: 760 })} />)
    expect(screen.getByRole('status')).toHaveTextContent('+20 XP')
    expect(screen.getByText('Hoàn thành bài tập')).toBeInTheDocument()
    expect(screen.getByText('Điểm từ 80%')).toBeInTheDocument()
    expect(screen.getByText('Bắt đầu chuỗi ngày học mới!')).toBeInTheDocument()
    expect(screen.getByText('Còn 1.240 XP nữa lên Chuyên gia.')).toBeInTheDocument()
  })

  test('hôm nay đã học từ trước: không báo chuỗi; lên danh hiệu thì báo', () => {
    render(<XpEarnedView xp={xp} before={stats({ activeToday: true, title: 'Tập sự' })} after={stats({ activeToday: true })} />)
    expect(screen.queryByText(/chuỗi/i)).not.toBeInTheDocument()
    expect(screen.getByText('Bạn vừa lên danh hiệu Tự tin!')).toBeInTheDocument()
  })

  test('lượt không có XP nói rõ vì sao, không hiện +0', () => {
    render(<XpEarnedView xp={{ items: [], total: 0, highScorePercent: 80 }} />)
    expect(screen.getByText(/đã nhận XP ở lượt trước/)).toBeInTheDocument()
    expect(screen.queryByText('+0 XP')).not.toBeInTheDocument()
  })

  test('màn kết quả lấy XP của đúng lượt và chuỗi từ ảnh chụp trước khi nộp', async () => {
    setAccessToken('t')
    const bank: Bank = { id: 7, title: 'Bộ 1', lessonId: 1, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions: [{ id: 1, type: 'CHOICE_ONE', prompt: 'Chọn', payload: {}, choices: [{ id: 5, label: 'A', content: 'So' }] }] }
    const r: AttemptResult = { id: 9, bankId: 7, score: 1, maxScore: 1, pendingJobs: [], passed: true, results: [{ questionId: 1, isCorrect: true }] }
    rememberStatsBefore(9, stats({ streakCurrent: 4 }))
    const calls = mockApi({
      '/api/grammar-elements': () => json(200, []),
      '/api/attempts/9': () => json(200, r),
      '/api/me/xp/attempts/9': () => json(200, xp),
      '/api/me/stats': () => json(200, stats({ activeToday: true, streakCurrent: 5, xp: 760 })),
    })
    render(wrap(<ResultView bank={bank} initial={r} onRetry={() => {}} />))
    expect(await screen.findByRole('region', { name: 'XP vừa nhận' })).toBeInTheDocument()
    expect(await screen.findByText('Chuỗi 5 ngày, giữ vững nhé!')).toBeInTheDocument()
    expect(calls).toContain('/api/me/xp/attempts/9')
  })

  test('màn kết quả bỏ qua khối XP khi không lấy được, điểm vẫn hiện', async () => {
    setAccessToken('t')
    const bank: Bank = { id: 7, title: 'Bộ 1', lessonId: 1, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions: [{ id: 1, type: 'CHOICE_ONE', prompt: 'Chọn', payload: {}, choices: [{ id: 5, label: 'A', content: 'So' }] }] }
    const r: AttemptResult = { id: 10, bankId: 7, score: 0, maxScore: 1, pendingJobs: [], passed: false, results: [{ questionId: 1, isCorrect: false }] }
    mockApi({ '/api/grammar-elements': () => json(200, []), '/api/attempts/10': () => json(200, r) })
    render(wrap(<ResultView bank={bank} initial={r} onRetry={() => {}} />))
    expect(await screen.findByRole('region', { name: 'Điểm' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'XP vừa nhận' })).not.toBeInTheDocument()
  })
})

describe('Cam theo trạng thái', () => {
  test('mỗi trạng thái có ảnh riêng; mặc định không đọc tên cho trình đọc màn hình', () => {
    const { rerender } = render(<CamMascot mood="happy" />)
    const img = document.querySelector('img')!
    expect(img).toHaveAttribute('data-mood', 'happy')
    expect(img).toHaveAttribute('alt', '')
    const srcs = new Set<string>()
    for (const mood of CAM_MOODS) {
      rerender(<CamMascot mood={mood} />)
      srcs.add(document.querySelector('img')!.getAttribute('src')!)
    }
    expect(srcs.size).toBe(CAM_MOODS.length)
  })

  test('có thể thay cách vẽ (Rive sau này) mà màn hình không phải sửa', () => {
    const seen: CamRenderProps[] = []
    const Fake = (p: CamRenderProps) => { seen.push(p); return <span>fake {p.mood}</span> }
    render(<CamRendererProvider value={Fake}><CamMascot mood="celebrate" labelled /></CamRendererProvider>)
    expect(screen.getByText('fake celebrate')).toBeInTheDocument()
    expect(seen.at(-1)?.label).toBeTruthy()
  })
})

describe('chúc mừng lên danh hiệu', () => {
  beforeEach(() => localStorage.clear())

  function mount(s: MeStats) {
    mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/me/stats': () => json(200, s) })
    return render(wrap(<AuthProvider><LevelUpCelebration /></AuthProvider>))
  }

  test('lần đầu gặp tài khoản trên máy chỉ ghi nhớ, không bật hộp', async () => {
    mount(stats())
    await vi.waitFor(() => expect(localStorage.getItem('pps.title.seen.v1')).toContain('Tự tin'))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  test('danh hiệu đổi lên thì bật hộp một lần; Esc đóng; tải lại không bật nữa', async () => {
    localStorage.setItem('pps.title.seen.v1', JSON.stringify({ 1: { title: 'Tập sự', xp: 480 } }))
    const first = mount(stats({ xp: 510 }))
    const dialog = await screen.findByRole('dialog', { name: 'Lên danh hiệu mới!' })
    expect(dialog).toHaveTextContent('Tự tin')
    // Tiêu điểm đặt trong effect sau khi hộp hiện, nên chờ thay vì kiểm ngay.
    await vi.waitFor(() => expect(screen.getByRole('button', { name: 'Học tiếp thôi' })).toHaveFocus())
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    first.unmount()
    mount(stats({ xp: 510 }))
    await new Promise((r) => setTimeout(r, 100)) // đủ để phiên và chỉ số tải xong
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})

describe('giảm chuyển động', () => {
  afterEach(() => { delete document.documentElement.dataset.ppsReduceMotion })

  test('tôn trọng cài đặt "Giảm chuyển động" của app, không chỉ của hệ điều hành', () => {
    document.documentElement.dataset.ppsReduceMotion = '1'
    expect(prefersReducedMotion()).toBe(true)
    document.documentElement.dataset.ppsReduceMotion = '0'
    expect(prefersReducedMotion()).toBe(!!window.matchMedia?.('(prefers-reduced-motion: reduce)').matches)
  })
})
