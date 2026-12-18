import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../../testUtils'
import type { PracticeSetCard } from './types'

const card = (id: number, over: Partial<PracticeSetCard> = {}): PracticeSetCard => ({
  id, title: `Đề ${id}`, description: 'Mô tả', skill: 'GRAMMAR', level: null, thumbnailUrl: null, questionCount: 12, isTrial: false, mode: 'PRACTICE',
  timeLimitSec: null, locked: false, topics: [], my: { attempts: 0, bestPercent: null, openAttemptId: null }, ...over,
})
const done = { attempts: 2, bestPercent: 80, openAttemptId: null }
const URL = '/api/me/courses/1/practice-sets'
const myCourse = { courseId: 1, slug: 'ielts', title: 'IELTS A', targetType: 'IELTS', status: 'ACTIVE', expiresAt: null, lastActivityAt: null, completedLessons: 1, totalLessons: 4, answeredQuestions: 0, correctQuestions: 0 }
const base = {
  '/api/auth/refresh': () => json(200, auth),
  '/api/me': () => json(200, { displayName: 'Lan' }),
  '/api/me/courses': () => json(200, [myCourse]),
  '/api/me/quota': () => json(200, { courses: [{ courseId: 1, quota: 10, remaining: 7, period: 'WEEK' }] }),
  '/api/me/courses/1/exercise-stats': () => json(200, { answered: 0, correct: 0, accuracy: null, typesPracticed: 0, byType: [], weakest: null, band: null }),
}
const HUB = '/bai-tap/khoa/1/luyen-tap'

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

describe('Luyện tập: thẻ kỹ năng dựng từ đề', () => {
  test('khóa chưa có đề thì báo trống nhưng vẫn có thẻ Luyện theo Topic', async () => {
    mockApi({ ...base, [URL]: () => json(200, []) })
    renderAt(HUB)
    expect(await screen.findByText('Chưa có đề luyện tập cho khóa này.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Luyện theo Topic/ })).toHaveAttribute('href', '/bai-tap/khoa/1/luyen-them')
  })

  test('chỉ hiện kỹ năng có đề, đếm đề, đã làm, chip Cam chấm và link đúng', async () => {
    mockApi({
      ...base,
      [URL]: () => json(200, [card(1), card(2, { my: done }), card(3, { skill: 'WRITING' }), card(4, { skill: 'LISTENING' })]),
    })
    renderAt(HUB)
    const grammar = await screen.findByRole('link', { name: /Ngữ pháp/ })
    expect(grammar).toHaveAttribute('href', '/bai-tap/khoa/1/luyen-tap/grammar')
    expect(grammar).toHaveTextContent('2 đề')
    expect(grammar).toHaveTextContent('Đã làm 1/2 đề')
    expect(grammar).not.toHaveTextContent('Cam chấm')
    const writing = screen.getByRole('link', { name: /Viết/ })
    expect(writing).toHaveAttribute('href', '/bai-tap/khoa/1/luyen-tap/writing')
    expect(writing).toHaveTextContent('Cam chấm')
    expect(screen.getByRole('link', { name: /Nghe/ })).toHaveAttribute('href', '/bai-tap/khoa/1/luyen-tap/listening')
    expect(screen.queryByRole('link', { name: /Từ vựng/ })).toBeNull()
    expect(screen.queryByRole('link', { name: /Nói/ })).toBeNull()
    expect(screen.getByText('Lượt Cam chấm:', { exact: false })).toBeInTheDocument()
  })
})

describe('Luyện tập: trang một kỹ năng', () => {
  const ROUTES = base

  test('chỉ liệt kê đề đúng kỹ năng; link cũ connective coi như ngữ pháp', async () => {
    mockApi({ ...ROUTES, [URL]: () => json(200, [card(1), card(2, { skill: 'LISTENING' })]) })
    renderAt(HUB + '/connective')
    expect(await screen.findByText('Đề 1')).toBeInTheDocument()
    expect(screen.queryByText('Đề 2')).toBeNull()
    expect(screen.getByRole('heading', { level: 1, name: 'Ngữ pháp' })).toBeInTheDocument()
  })

  test('lọc trạng thái, tìm theo tên và chủ đề (đề không gắn chủ đề luôn hiện)', async () => {
    mockApi({
      ...ROUTES,
      [URL]: () =>
        json(200, [card(1, { topics: [{ id: 5, title: 'Chào hỏi' }] }), card(2, { my: done, topics: [{ id: 6, title: 'Du lịch' }] }), card(3)]),
    })
    renderAt(HUB + '/grammar')
    await screen.findByText('Đề 1')
    await userEvent.click(screen.getByRole('button', { name: 'Đã làm' }))
    expect(screen.queryByText('Đề 1')).toBeNull()
    expect(screen.getByText('Đề 2')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Chưa làm' }))
    expect(screen.getByText('Đề 1')).toBeInTheDocument()
    expect(screen.queryByText('Đề 2')).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: 'Tất cả' }))
    await userEvent.selectOptions(screen.getByLabelText('Chủ đề'), '5')
    expect(screen.queryByText('Đề 2')).toBeNull()
    expect(screen.getByText('Đề 3')).toBeInTheDocument()
    await userEvent.type(screen.getByRole('searchbox', { name: 'Tìm đề' }), 'zzz')
    expect(screen.getByText('Không có đề nào khớp bộ lọc.')).toBeInTheDocument()
  })

  test('đề khóa dẫn tới trang khóa; Viết hiện lượt chấm', async () => {
    mockApi({ ...ROUTES, [URL]: () => json(200, [card(1, { skill: 'WRITING', locked: true, isTrial: true })]) })
    renderAt(HUB + '/writing')
    expect(await screen.findByRole('link', { name: 'Trả phí · Mở khóa' })).toHaveAttribute('href', '/khoa-hoc/ielts')
    expect(screen.getByText('Học thử')).toBeInTheDocument()
    expect(screen.getByText('Lượt chấm: 7/10 tuần này')).toBeInTheDocument()
  })

  test('Bắt đầu gửi courseId rồi vào màn làm bài', async () => {
    let body: unknown
    mockApi({
      ...ROUTES,
      [URL]: () => json(200, [card(7)]),
      '/api/banks/7/attempts': (b) => {
        body = b
        return json(201, { id: 90, bankId: 7, startedAt: 'x', timeLimitSec: null })
      },
      '/api/banks/7': () => json(200, { id: 7, title: 'Đề 7', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions: [], groups: [] }),
    })
    const { router } = renderAt(HUB + '/grammar') as unknown as { router?: { state: { location: { pathname: string } } } }
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await vi.waitFor(() => expect(body).toEqual({ courseId: 1 }))
    if (router) await vi.waitFor(() => expect(router.state.location.pathname).toBe('/bai-tap/7'))
  })

  test('lỗi 409 hiện thông điệp backend và ở lại trang', async () => {
    mockApi({ ...ROUTES, [URL]: () => json(200, [card(7)]), '/api/banks/7/attempts': () => apiError(409, 'Đề chưa được xuất bản.') })
    renderAt(HUB + '/grammar')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Đề chưa được xuất bản.')
  })

  test('kỹ năng lạ báo không tìm thấy', async () => {
    mockApi({ ...ROUTES, [URL]: () => json(200, []) })
    renderAt(HUB + '/abc')
    expect(await screen.findByText('Không tìm thấy kỹ năng')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '← Về Luyện tập' })).toHaveAttribute('href', HUB)
  })
})

const listeningUrl = HUB + '/listening'
const partsUrl = '/api/banks/7/forced-parts'
const attemptsUrl = '/api/banks/7/attempts'
const openUrl = '/api/me/attempts?bankId=7&open=true&limit=1'
const part = (id: number, done = false) => ({
  groupId: id, title: `Part ${id}`, correct: done ? 1 : null, total: 1, passPct: 70,
  passed: done ? true : null, inAttempt: false, done, attemptNo: done ? 1 : 0,
})
const listeningBank = (partId: number, playbackMode = 'LOCKED') => ({
  id: 7, title: 'Đề 7', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, playbackMode,
  questions: [{
    id: partId, type: 'CHOICE_ONE', prompt: `Câu phần ${partId}`, payload: {}, groupId: partId,
    choices: [{ id: partId * 10 + 1, label: 'A', content: `Đáp án phần ${partId}` }, { id: partId * 10 + 2, label: 'B', content: 'Khác' }],
  }],
  groups: [1, 2].map((id) => ({ id, title: `Part ${id}`, instruction: null, passageHtml: null, sortOrder: id, hasAudio: false, audioDurationMs: null })),
})
const started = (id: number) => ({ id, bankId: 7, startedAt: 'x', timeLimitSec: null })
const listeningRoutes = {
  ...base,
  [URL]: () => json(200, [card(7, { skill: 'LISTENING' })]),
  '/api/grammar-elements': () => json(200, []),
  '/api/banks/7': () => json(200, listeningBank(1)),
  [partsUrl]: () => json(200, { byPart: true, allDone: false, parts: [part(1), part(2)] }),
  [openUrl]: () => json(200, { data: [started(91)] }),
  '/api/attempts/91/progress': () => json(200, { attemptId: 91, paused: false }),
  '/api/attempts/91/forced-hints': () => json(200, { hints: [] }),
}

describe('Luyện ép từ trang đề Nghe', () => {
  test('gửi đúng khóa và một phần, nộp phần 1 rồi mở phần 2 từ popup', async () => {
    let currentPart = 1
    const start = vi.fn((body: unknown) => {
      currentPart = (body as { partIds?: number[] }).partIds?.[0] ?? 1
      return json(201, started(90 + currentPart))
    })
    mockApi({
      ...listeningRoutes,
      '/api/banks/7': () => json(200, listeningBank(currentPart)),
      [attemptsUrl]: start,
      '/api/attempts/91/submit': () => json(200, {
        id: 91, bankId: 7, forced: {
          correctCount: 1, totalCount: 1, percent: 100, passPct: 70, passed: null, attemptNo: 1, hintEveryN: 3,
          byPart: true, partRetry: true, allDone: false, parts: [{ ...part(1, true), inAttempt: true }, part(2)],
        },
      }),
      '/api/attempts/92/progress': () => json(200, { attemptId: 92, paused: false }),
      '/api/attempts/92/forced-hints': () => json(200, { hints: [] }),
    })
    const router = renderAt(listeningUrl)
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByText('Phần 1/2 · Part 1')).toBeInTheDocument()
    expect(start.mock.calls.map(([body]) => body)).toEqual([{ courseId: 1, partIds: [1] }])
    expect(router.state.location).toMatchObject({ pathname: '/bai-tap/7', state: { forcedQueue: [1, 2] } })

    await userEvent.click(await screen.findByRole('radio', { name: /Đáp án phần 1/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Nộp phần này' }))
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Nộp phần này' }))
    const popup = await screen.findByRole('alertdialog')
    expect(popup).toHaveTextContent('1/2 phần')
    await userEvent.click(within(popup).getByRole('button', { name: 'Phần tiếp theo' }))
    expect(await screen.findByText('Phần 2/2 · Part 2')).toBeInTheDocument()
    expect(start.mock.calls.map(([body]) => body)).toEqual([{ courseId: 1, partIds: [1] }, { partIds: [2] }])
  })

  test('đã nộp phần 1 thì mở phần chưa làm đầu tiên', async () => {
    const start = vi.fn((_body: unknown) => json(201, started(91)))
    mockApi({
      ...listeningRoutes,
      [URL]: () => json(200, [card(7, { skill: 'LISTENING', my: { ...done, attempts: 1 } })]),
      '/api/banks/7': () => json(200, listeningBank(2)),
      [partsUrl]: () => json(200, { byPart: true, allDone: false, parts: [part(1, true), part(2)] }),
      [attemptsUrl]: start,
    })
    const router = renderAt(listeningUrl)
    await userEvent.click(await screen.findByRole('button', { name: 'Làm lại' }))
    expect(await screen.findByText('Phần 2/2 · Part 2')).toBeInTheDocument()
    expect(start.mock.calls.map(([body]) => body)).toEqual([{ courseId: 1, partIds: [2] }])
    expect(router.state.location.state.forcedQueue).toEqual([2])
  })

  test('lỗi đọc trạng thái phần hiện trên thẻ và không tạo lượt', async () => {
    const start = vi.fn(() => json(201, started(91)))
    mockApi({ ...listeningRoutes, [partsUrl]: () => apiError(503, 'Không tải được các phần.'), [attemptsUrl]: start })
    const router = renderAt(listeningUrl)
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Không tải được các phần.')
    expect(router.state.location.pathname).toBe(listeningUrl)
    expect(start).not.toHaveBeenCalled()
  })

  test('làm tiếp lượt dở đi thẳng vào phần đang mở và không tạo lượt', async () => {
    const start = vi.fn(() => json(201, started(91)))
    mockApi({
      ...listeningRoutes,
      [URL]: () => json(200, [card(7, { skill: 'LISTENING', my: { ...done, openAttemptId: 91 } })]),
      [attemptsUrl]: start,
    })
    renderAt(listeningUrl)
    await userEvent.click(await screen.findByRole('button', { name: 'Làm tiếp' }))
    expect(await screen.findByText('Phần 1/2 · Part 1')).toBeInTheDocument()
    expect(start).not.toHaveBeenCalled()
  })

  test('đề Nghe không chấm từng phần chỉ gửi mã khóa khi bắt đầu', async () => {
    const start = vi.fn((_body: unknown) => json(201, started(91)))
    mockApi({
      ...listeningRoutes,
      '/api/banks/7': () => json(200, listeningBank(1, 'FREE')),
      [partsUrl]: () => json(200, { byPart: false, parts: [] }),
      [attemptsUrl]: start,
    })
    const router = renderAt(listeningUrl)
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByRole('article', { name: 'Câu 1' })).toBeInTheDocument()
    expect(start.mock.calls.map(([body]) => body)).toEqual([{ courseId: 1 }])
    expect(router.state.location.state).not.toHaveProperty('forcedQueue')
  })
})
