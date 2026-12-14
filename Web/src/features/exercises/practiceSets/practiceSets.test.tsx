import { screen } from '@testing-library/react'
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
