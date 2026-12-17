import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import type { RoadmapTopic } from '../home/types'

// Tester (FR-LMS-06, D-226): luồng thật "làm xong bộ → sang mục kế tiếp", không giả PracticeSession.
const bank = (id: number, title: string, extra = {}) => ({
  id, title, lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null,
  questions: [{ id: id * 10, type: 'CHOICE_ONE', prompt: `Câu của ${title}`, payload: {}, choices: [{ id: id * 10 + 1, label: 'A', content: 'Yes' }] }],
  ...extra,
})
const B = (id: number) => ({ kind: 'BANK' as const, id })
const L = (id: number) => ({ kind: 'LESSON' as const, id })
const unit = (id: number, over: Partial<RoadmapTopic>): RoadmapTopic => ({
  id, title: `Unit ${id}`, skill: null, isFreeTrial: false, locked: false, completedLessons: 0, totalLessons: 0, xpEarned: 0, status: 'IN_PROGRESS', lessons: [], banks: [], ...over,
})
const rb = (id: number, title: string) => ({ id, title, lessonId: null as unknown as number, questionCount: 1 }) // máy chủ trả null khi bộ không gắn bài
const roadmap = { resume: null, levels: [{ id: 1, code: 'A', title: 'A', topics: [
  // unit 11: chỉ bài tập A → B → bộ IELTS
  unit(11, { banks: [rb(7, 'Bộ A'), rb(8, 'Bộ B'), rb(9, 'Bộ IELTS')], sections: [{ id: 1, title: 'Luyện', skill: null, items: [B(7), B(8), B(9)] }] }),
  // unit 12: bài giảng 101 → Bộ A → bộ IELTS
  unit(12, {
    totalLessons: 1, banks: [rb(7, 'Bộ A'), rb(9, 'Bộ IELTS')],
    lessons: [{ id: 101, title: 'Bài một', type: 'VIDEO', durationSec: 60, order: 1, completed: true, watchedSec: 60, maxPositionSec: 60, lastWatchedAt: null }],
    sections: [{ id: 2, title: 'Đọc', skill: 'READING', items: [L(101), B(7), B(9)] }],
  }),
] }] }

function wire(over: Record<string, () => Response> = {}) {
  const done = (attempt: number, b: number) => ({ id: attempt, bankId: b, submittedAt: '2026-12-17T00:00:00Z', score: 1, maxScore: 1, results: [{ questionId: b * 10, isCorrect: true }] })
  const bankApi = (b: number, data: unknown) => {
    const a = 100 + b
    return {
      [`/api/banks/${b}`]: () => json(200, data),
      [`/api/me/attempts?bankId=${b}&open=true&limit=1`]: () => json(200, { data: [] }),
      [`/api/banks/${b}/attempts`]: () => json(201, { id: a, bankId: b, startedAt: 'x', timeLimitSec: null }),
      [`/api/attempts/${a}/progress`]: () => json(200, { attemptId: a, paused: false }),
      [`/api/attempts/${a}/submit`]: () => json(200, done(a, b)),
      [`/api/attempts/${a}`]: () => json(200, done(a, b)),
    }
  }
  return mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me': () => json(200, { displayName: 'Lan' }),
    '/api/me/courses/1/roadmap': () => json(200, roadmap),
    '/api/lessons/101': () => json(200, { id: 101, title: 'Bài một', type: 'VIDEO', durationSec: 60, video: null, courseId: 1, courseSlug: 'k', courseTitle: 'Khóa', topicId: 12, topicTitle: 'Unit 12', levelId: 1 }),
    '/api/lessons/101/progress': () => json(200, { lessonId: 101, watchedSec: 60, maxPositionSec: 60, completed: true, completedAt: null }),
    ...bankApi(7, bank(7, 'Bộ A')),
    ...bankApi(8, bank(8, 'Bộ B')),
    ...bankApi(9, bank(9, 'Bộ IELTS', { ielts: true, skill: 'READING' })),
    ...over,
  })
}

async function finish() {
  await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
  await userEvent.click(await screen.findByRole('radio', { name: /Yes/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
  await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
}

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
})
afterEach(() => vi.unstubAllGlobals())

describe('/bai-tap/:id?khoa=&unit= (unit chỉ có bài tập)', () => {
  test('xong bộ A bấm sang bộ B: thấy màn mở đầu của B, không còn kết quả hay nút của A; làm B được như thường', async () => {
    wire()
    const r = renderAt('/bai-tap/7?khoa=1&unit=11')
    expect(await screen.findByRole('heading', { name: 'Bộ A' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Làm bài tập tiếp theo →' })).toBeNull() // chưa có kết quả thì chưa có nút
    await finish()
    expect(await screen.findByRole('button', { name: 'Làm lại' })).toBeInTheDocument()
    await userEvent.click(await screen.findByRole('button', { name: 'Làm bài tập tiếp theo →' }))

    expect(await screen.findByRole('heading', { name: 'Bộ B' })).toBeInTheDocument()
    expect(r.state.location.pathname + r.state.location.search).toBe('/bai-tap/8?khoa=1&unit=11')
    expect(screen.getByRole('button', { name: 'Bắt đầu' })).toBeEnabled()
    expect(screen.queryByRole('button', { name: 'Làm lại' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Làm bài tập tiếp theo →' })).toBeNull()
    await finish()
    expect(await screen.findByRole('button', { name: 'Làm bài tập tiếp theo →' })).toBeInTheDocument()
  })

  test('bấm Làm lại sau khi có kết quả: nút sang mục kế tiếp ẩn đến khi có kết quả mới', async () => {
    wire()
    renderAt('/bai-tap/7?khoa=1&unit=11')
    await finish()
    await screen.findByRole('button', { name: 'Làm bài tập tiếp theo →' })
    await userEvent.click(screen.getByRole('button', { name: 'Làm lại' }))
    await screen.findByRole('button', { name: 'Bắt đầu' })
    expect(screen.queryByRole('button', { name: 'Làm bài tập tiếp theo →' })).toBeNull()
  })

  test('chỉ có ?khoa (bài kiểm tra khóa): nộp xong chuyển sang màn kết quả kiểm tra khóa như cũ', async () => {
    const calls = wire()
    const r = renderAt('/bai-tap/7?khoa=1')
    await finish()
    await waitFor(() => expect(r.state.location.pathname).toBe('/bai-tap/khoa/1/kiem-tra/107/ket-qua'))
    expect(calls).not.toContain('/api/me/courses/1/roadmap')
  })

  test('không tham số, unit sai hoặc bộ không thuộc unit: màn /bai-tap như cũ, không có nút kế tiếp', async () => {
    for (const path of ['/bai-tap/7', '/bai-tap/7?khoa=1&unit=999', '/bai-tap/7?khoa=abc&unit=11']) {
      wire()
      setAccessToken(null)
      const r = renderAt(path)
      await finish()
      expect(await screen.findByRole('button', { name: 'Làm lại' })).toBeInTheDocument()
      expect(r.state.location.pathname).toBe('/bai-tap/7')
      expect(screen.queryByRole('button', { name: /tiếp theo →/ })).toBeNull()
      expect(screen.queryByRole('link', { name: 'Hoàn tất chủ đề →' })).toBeNull()
      document.body.innerHTML = ''
    }
  })
})

// Bộ IELTS mở khung thi riêng nhưng giữ ngữ cảnh unit để còn nút sang mục kế tiếp.
describe('mục kế tiếp là bộ IELTS', () => {
  test('từ màn /bai-tap: sang /ielts/:id, giữ ?khoa&unit', async () => {
    wire()
    const r = renderAt('/bai-tap/8?khoa=1&unit=11')
    await finish()
    await userEvent.click(await screen.findByRole('button', { name: 'Làm bài tập tiếp theo →' }))
    await waitFor(() => expect(r.state.location.pathname).toBe('/ielts/9'))
    expect(r.state.location.search).toBe('?khoa=1&unit=11')
  })

  test('từ bài giảng: rời Không gian học sang /ielts/:id, nút quay lại của trình duyệt về bộ vừa làm', async () => {
    wire()
    const r = renderAt('/bai-giang/101?baiTap=7')
    await finish()
    await screen.findByRole('complementary', { name: 'Bài trong chủ đề' })
    await userEvent.click((await screen.findAllByRole('button', { name: 'Làm bài tập tiếp theo →' }))[0])
    await waitFor(() => expect(r.state.location.pathname + r.state.location.search).toBe('/ielts/9?khoa=1&unit=12'))
    await r.navigate(-1)
    await waitFor(() => expect(r.state.location.pathname + r.state.location.search).toBe('/bai-giang/101?baiTap=7'))
  })
})

describe('bài tập nhúng trong bài giảng', () => {
  test('bấm Làm lại: nút desktop sang mục kế tiếp ẩn đến khi có kết quả mới', async () => {
    wire()
    renderAt('/bai-giang/101?baiTap=7')
    await screen.findByRole('complementary', { name: 'Bài trong chủ đề' })
    expect(await screen.findAllByRole('button', { name: 'Làm bài tập tiếp theo →' })).toHaveLength(1) // chỉ thanh dưới mobile
    await finish()
    await waitFor(() => expect(screen.getAllByRole('button', { name: 'Làm bài tập tiếp theo →' })).toHaveLength(2))
    await userEvent.click(screen.getByRole('button', { name: 'Làm lại' }))
    await screen.findByRole('button', { name: 'Bắt đầu' })
    expect(screen.getAllByRole('button', { name: 'Làm bài tập tiếp theo →' })).toHaveLength(1)
  })
})

test('kết quả IELTS có nút sang mục kế tiếp; mở lẻ không kèm unit thì không có', async () => {
  const { IeltsResult } = await import('../ielts/IeltsResult')
  const { UnitNextContext, useUnitNext } = await import('../lectures/unitNext')
  const { QueryClient, QueryClientProvider } = await import('@tanstack/react-query')
  const { MemoryRouter } = await import('react-router')
  const { render } = await import('@testing-library/react')
  const Host = () => (
    <UnitNextContext.Provider value={useUnitNext(7)}>
      <IeltsResult bank={bank(7, 'Bộ A') as never} attemptId={107} onRetry={() => {}} />
    </UnitNextContext.Provider>
  )
  const show = (url: string) => render(<QueryClientProvider client={new QueryClient()}><MemoryRouter initialEntries={[url]}><Host /></MemoryRouter></QueryClientProvider>)
  wire()
  const v = show('/ielts/7?khoa=1&unit=11')
  expect(await screen.findByRole('button', { name: 'Làm bài tập tiếp theo →' })).toBeInTheDocument()
  v.unmount()
  show('/ielts/7')
  expect(await screen.findByRole('button', { name: 'Làm lại' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Làm bài tập tiếp theo →' })).toBeNull()
})
