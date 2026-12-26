import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { json, mockApi, renderAt } from '../../testUtils'
import { saveLive, saveResultRef } from './store'
import type { Live, PlacementResult } from './types'

// D-262 đợt 3: thi Nói (đặc tả 16.3–16.5).
const PATH = '/kiem-tra-dau-vao'
const ATT = '/api/placement/attempts/7'
const session = { id: 3, startsAt: '2026-12-27T01:00:00Z', entryUntil: '2026-12-27T01:15:00Z' }
const live = (over: Partial<Live> = {}): Live => ({
  stage: 'SPEAKING', code: 'ABCD2345', session, sessionIssue: null, writingRemainingSec: null, writingTimeLimitSec: 3600,
  serverNow: '2026-12-26T00:00:00Z', refreshSec: 10, speaking: { invited: false, roomUrl: null }, retake: false, ...over,
})
const result = (over: Partial<PlacementResult> = {}): PlacementResult => ({
  attemptId: 7, testId: 1, testTitle: 'IELTS 4 kỹ năng', kind: 'IELTS', submittedAt: 'x', overallBand: null, overallLevel: null, recommendedCourse: null,
  skills: { READING: { correct: 2, total: 3, percent: 66.67, band: 5.5, level: null } }, pendingSkills: ['WRITING', 'SPEAKING'], manualSkills: {}, ...over,
})
const state = (l: Live, r = result()) => () => json(200, { status: 'SUBMITTED', remainingSec: 0, result: r, live: l })
const questions = () => json(200, {
  groups: [],
  questions: [
    { id: 32, skill: 'SPEAKING', type: 'SPEAKING', prompt: 'Part 2', payload: { part: 2, prompt: 'Describe a trip', cueCard: ['where you went', 'who with'] } },
    { id: 31, skill: 'SPEAKING', type: 'SPEAKING', prompt: 'Do you work or study?', payload: { part: 1, prompt: 'Do you work or study?' } },
  ],
})

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  sessionStorage.clear()
  saveLive({ attemptId: 7, guestToken: 'tok' })
  saveResultRef({ attemptId: 7, guestToken: 'tok' })
  document.title = 'PPS Smart English'
})
afterEach(() => { vi.useRealTimers(); vi.unstubAllGlobals() })

test('chờ mời: đề theo Part có thẻ gợi ý, không nút vào phòng, không đổi tiêu đề tab', async () => {
  mockApi({ [ATT]: state(live()), [`${ATT}/speaking`]: questions })
  renderAt(PATH)
  expect(await screen.findByText('Chờ giáo viên mời thi Nói')).toBeInTheDocument()
  const set = await screen.findByRole('region', { name: 'Đề Nói' })
  expect(within(set).getAllByRole('heading').map((h) => h.textContent)).toEqual(['Part 1', 'Part 2'])
  expect(within(set).getByText('who with')).toBeInTheDocument()
  expect(within(set).getAllByText('Do you work or study?')).toHaveLength(1)
  expect(screen.getByText('Giáo viên đang chấm bài')).toBeInTheDocument()
  expect(screen.getByText('Chưa có điểm')).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Vào phòng' })).not.toBeInTheDocument()
  expect(screen.getByText('Lưu lại mã này để vào thi Nói trên máy khác.')).toBeInTheDocument()
  expect(document.title).toBe('PPS Smart English')
})

test('được mời có link: mở tab mới, đổi tiêu đề tab, rời màn thì trả lại', async () => {
  const u = userEvent.setup()
  mockApi({ [ATT]: state(live({ speaking: { invited: true, roomUrl: 'https://meet.example.com/abc' } })), [`${ATT}/speaking`]: questions, '/api/placement/tests': () => json(200, []) })
  renderAt(PATH)
  const room = await screen.findByRole('link', { name: 'Vào phòng' })
  expect(room).toHaveAttribute('href', 'https://meet.example.com/abc')
  expect(room).toHaveAttribute('target', '_blank')
  expect(room).toHaveAttribute('rel', 'noopener noreferrer')
  expect(document.title).toBe('Đến lượt bạn thi Nói')
  await u.click(screen.getByRole('button', { name: 'Không phải bài của tôi' }))
  expect(document.title).toBe('PPS Smart English')
})

test.each([null, 'http://meet.example.com', 'javascript:alert(1)', 'abc'])('được mời, link %s: không có nút vào phòng', async (roomUrl) => {
  mockApi({ [ATT]: state(live({ speaking: { invited: true, roomUrl } })), [`${ATT}/speaking`]: questions })
  renderAt(PATH)
  expect(await screen.findByText('Đến lượt bạn thi Nói. Giáo viên sẽ hướng dẫn vào phòng.')).toBeInTheDocument()
  expect(screen.queryByRole('link', { name: 'Vào phòng' })).not.toBeInTheDocument()
})

test('làm mới cả khi tab ẩn: lời mời tự hiện', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const hidden = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden')
  let current = live()
  mockApi({ [ATT]: () => state(current)(), [`${ATT}/speaking`]: questions })
  renderAt(PATH)
  await screen.findByText('Chờ giáo viên mời thi Nói')
  act(() => { window.dispatchEvent(new Event('visibilitychange')) })
  current = live({ speaking: { invited: true, roomUrl: null } })
  await act(() => vi.advanceTimersByTimeAsync(10_500))
  expect(await screen.findByText(/Giáo viên sẽ hướng dẫn/)).toBeInTheDocument()
  hidden.mockRestore()
})

test('vắng: báo, chọn ca thi Nói, giữ điểm Viết, không gọi đề Nói', async () => {
  const calls = mockApi({
    [ATT]: state(live({ stage: 'CHOOSE_SESSION', sessionIssue: 'ABSENT', session: null, speaking: { invited: false, roomUrl: null } }), result({ pendingSkills: ['SPEAKING'], manualSkills: { WRITING: { band: 6, comment: null } } })),
    [`${ATT}/sessions`]: () => json(200, [{ ...session, seatsLeft: 2 }]),
  })
  renderAt(PATH)
  expect(await screen.findByText('Bạn đã vắng phần Nói. Hãy chọn ca khác.')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Chọn ca thi Nói' })).toBeInTheDocument()
  expect(screen.getByText('Band 6.0')).toBeInTheDocument()
  expect(calls).not.toContain(`${ATT}/speaking`)
})

test('thi lại chờ ca: không có giờ làm Viết và nút bắt đầu, đổi được ca', async () => {
  const u = userEvent.setup()
  mockApi({ [ATT]: state(live({ stage: 'WAITING', retake: true })), [`${ATT}/sessions`]: () => json(200, []) })
  renderAt(PATH)
  expect(await screen.findByRole('heading', { name: 'Chờ tới ca thi Nói' })).toBeInTheDocument()
  expect(screen.getByText('08:00 · giáo viên sẽ mời bạn vào phòng')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Bắt đầu Viết' })).not.toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Đổi ca' }))
  expect(await screen.findByRole('heading', { name: 'Chọn ca thi Nói' })).toBeInTheDocument()
})

test('trước khi nộp Viết: ghi Viết, Nói; không gọi đề Nói', async () => {
  const calls = mockApi({ [ATT]: state(live({ stage: 'CHOOSE_SESSION', session: null, speaking: null })), [`${ATT}/sessions`]: () => json(200, []) })
  renderAt(PATH)
  expect(await screen.findByRole('heading', { name: 'Chọn ca thi Viết, Nói' })).toBeInTheDocument()
  expect(screen.getAllByText('Chưa thi')).toHaveLength(2)
  expect(calls).not.toContain(`${ATT}/speaking`)
})

test('chấm Nói trước Viết: hiện band Nói, Viết đang chấm, chưa có band tổng', async () => {
  mockApi({ [ATT]: state(live({ stage: 'GRADING' }), result({ pendingSkills: ['WRITING'], manualSkills: { SPEAKING: { band: 7, comment: 'Phát âm rõ' } } })) })
  renderAt(PATH)
  expect(await screen.findByText('Band 7.0')).toBeInTheDocument()
  expect(screen.getByText('Phát âm rõ')).toBeInTheDocument()
  expect(screen.getByText('Giáo viên đang chấm bài')).toBeInTheDocument()
  expect(screen.queryByLabelText('Band tổng')).not.toBeInTheDocument()
})

test('đủ band: band tổng, Viết và Nói, không còn mã', async () => {
  mockApi({ [ATT]: state(live({ stage: 'DONE' }), result({ overallBand: 6.5, pendingSkills: [], manualSkills: { WRITING: { band: 6, comment: null }, SPEAKING: { band: 7, comment: null } } })) })
  renderAt(PATH)
  expect(await screen.findByLabelText('Band tổng')).toBeInTheDocument()
  expect(screen.getByText('Band 6.0')).toBeInTheDocument()
  expect(screen.getByText('Band 7.0')).toBeInTheDocument()
  expect(screen.queryByText('ABCD2345')).not.toBeInTheDocument()
})
