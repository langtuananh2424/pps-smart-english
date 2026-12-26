import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { json, mockApi, renderAt } from '../../testUtils'
import { saveLive, saveResultRef } from './store'
import type { Live, PlacementResult } from './types'

// D-262 đợt 3, D-263: thi Nói (đặc tả 16.3–16.5, 17).
const PATH = '/kiem-tra-dau-vao'
const ATT = '/api/placement/attempts/7'
const session = { id: 3, startsAt: '2026-12-27T01:00:00Z', entryUntil: '2026-12-27T01:15:00Z' }
const live = (over: Partial<Live> = {}): Live => ({
  stage: 'SPEAKING', code: 'ABCD2345', session, sessionIssue: null, writingRemainingSec: null, writingTimeLimitSec: 3600,
  serverNow: '2026-12-26T00:00:00Z', refreshSec: 10, speaking: { invited: false, roomUrl: null, requested: false }, retake: false, ...over,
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
  expect(screen.getByText('Lưu lại mã này để vào thi trên máy khác.')).toBeInTheDocument()
  expect(document.title).toBe('PPS Smart English')
})

test('được mời có link: mở tab mới, đổi tiêu đề tab, rời màn thì trả lại', async () => {
  const u = userEvent.setup()
  mockApi({ [ATT]: state(live({ speaking: { invited: true, roomUrl: 'https://meet.example.com/abc', requested: false } })), [`${ATT}/speaking`]: questions, '/api/placement/tests': () => json(200, []) })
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
  mockApi({ [ATT]: state(live({ speaking: { invited: true, roomUrl, requested: false } })), [`${ATT}/speaking`]: questions })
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
  current = live({ speaking: { invited: true, roomUrl: null, requested: false } })
  await act(() => vi.advanceTimersByTimeAsync(10_500))
  expect(await screen.findByText(/Giáo viên sẽ hướng dẫn/)).toBeInTheDocument()
  hidden.mockRestore()
})

const speakingUrl = `${ATT}/speaking/request`
const slots = () => json(200, [{ ...session, seatsLeft: 2 }])
const idle = { invited: false, roomUrl: null, requested: false }
const asked = { ...idle, requested: true }
const choosing = (over: Partial<Live> = {}) => live({ stage: 'CHOOSE_SESSION', session: null, speaking: idle, ...over })
const fail = (status: number, code: string) => json(status, { error: { code, message: `lỗi ${code}` } })
const before = (a: string, b: string) => expect(document.body.textContent!.indexOf(a)).toBeLessThan(document.body.textContent!.indexOf(b))

test('vắng: báo, xin thi ngay hoặc chọn ca, giữ điểm Viết, vẫn có đề Nói', async () => {
  mockApi({
    [ATT]: state(choosing({ sessionIssue: 'ABSENT' }), result({ pendingSkills: ['SPEAKING'], manualSkills: { WRITING: { band: 6, comment: null } } })),
    [`${ATT}/sessions`]: slots,
    [`${ATT}/speaking`]: questions,
  })
  renderAt(PATH)
  expect(await screen.findByText('Bạn đã vắng phần Nói. Hãy xin thi lại hoặc chọn ca khác.')).toHaveAttribute('role', 'alert')
  expect(screen.getByRole('button', { name: 'Xin thi ngay' })).toBeEnabled()
  expect(screen.getByRole('heading', { name: 'Hoặc chọn ca' })).toBeInTheDocument()
  expect(screen.getByText('Band 6.0')).toBeInTheDocument()
  expect(await screen.findByRole('region', { name: 'Đề Nói' })).toBeInTheDocument()
})

test('thứ tự màn: thông báo, thẻ Nói, danh sách ca, mã, đề Nói, kết quả', async () => {
  mockApi({ [ATT]: state(choosing({ sessionIssue: 'CANCELLED' })), [`${ATT}/sessions`]: slots, [`${ATT}/speaking`]: questions })
  renderAt(PATH)
  await screen.findByRole('region', { name: 'Đề Nói' })
  await screen.findByRole('button', { name: /^Chọn ca 08:00/ })
  before('Ca thi đã bị hủy', 'Xin thi ngay')
  before('Xin thi ngay', 'Hoặc chọn ca')
  before('còn 2 chỗ', 'MÃ DỰ THI')
  before('MÃ DỰ THI', 'Thẻ gợi ý')
  before('Thẻ gợi ý', 'Kết quả phần đã làm')
})

test('xin thi ngay rồi bỏ yêu cầu: gửi đúng một lần kèm token, giữ focus, đề Nói không tải lại', async () => {
  const u = userEvent.setup()
  let current = choosing()
  let release = () => {}
  const request = vi.fn((_: unknown, init?: RequestInit): Response => {
    expect(new Headers(init?.headers).get('X-Placement-Token')).toBe('tok')
    current = init?.method === 'DELETE' ? choosing() : live({ session: null, speaking: asked })
    if (init?.method === 'DELETE') return json(200, {})
    // Trả lời chậm: bấm lần hai rơi vào lúc đang gửi.
    return new Promise<Response>((done) => { release = () => done(json(200, {})) }) as unknown as Response
  })
  const set = vi.fn(questions)
  mockApi({ [ATT]: () => state(current)(), [`${ATT}/sessions`]: slots, [`${ATT}/speaking`]: set, [speakingUrl]: request })
  renderAt(PATH)
  const paper = await screen.findByRole('region', { name: 'Đề Nói' })
  await u.dblClick(screen.getByRole('button', { name: 'Xin thi ngay' }))
  expect(screen.getByRole('button', { name: 'Xin thi ngay' })).toBeDisabled()
  act(() => release())
  expect(await screen.findByText('Đang chờ giáo viên duyệt')).toHaveAttribute('role', 'status')
  expect(request).toHaveBeenCalledTimes(1)
  expect(screen.getByRole('heading', { name: 'Thi Nói' })).toHaveFocus()
  expect(screen.queryByRole('button', { name: 'Xin thi ngay' })).not.toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Hoặc chọn ca' })).not.toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Chọn ca' }))
  expect(await screen.findByRole('heading', { name: 'Chọn ca thi Nói' })).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Bỏ yêu cầu' }))
  expect(await screen.findByRole('button', { name: 'Xin thi ngay' })).toBeInTheDocument()
  expect(request.mock.calls[1][1]?.method).toBe('DELETE')
  expect(screen.getByRole('region', { name: 'Đề Nói' })).toBe(paper)
  expect(set).toHaveBeenCalledTimes(1)
})

test('bị hẹn lại khi đang giữ ca: câu riêng, xin lại được; 409 locked thì đọc lại trạng thái', async () => {
  const u = userEvent.setup()
  let current = live({ stage: 'WAITING', sessionIssue: 'DECLINED', speaking: idle })
  mockApi({
    [ATT]: () => state(current)(),
    [`${ATT}/speaking`]: questions,
    [speakingUrl]: () => {
      current = live({ speaking: { invited: true, roomUrl: null, requested: false } })
      return fail(409, 'placement_session_locked')
    },
  })
  renderAt(PATH)
  expect(await screen.findByText('Giáo viên chưa thi ngay được. Bạn vẫn giữ ca đã chọn.')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Đổi ca' })).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Xin thi ngay' }))
  expect(await screen.findByText(/Giáo viên sẽ hướng dẫn/)).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Xin thi ngay' })).not.toBeInTheDocument()
  expect(screen.getByText('lỗi placement_session_locked')).toBeInTheDocument()
})

test('xin thi ngay mà token hết hiệu lực: báo nhập lại mã', async () => {
  const u = userEvent.setup()
  mockApi({ [ATT]: state(choosing()), [`${ATT}/sessions`]: slots, [`${ATT}/speaking`]: questions, [speakingUrl]: () => fail(404, 'attempt_not_found') })
  renderAt(PATH)
  await u.click(await screen.findByRole('button', { name: 'Xin thi ngay' }))
  expect(await screen.findByRole('button', { name: 'Nhập lại mã' })).toBeInTheDocument()
})

test('chờ duyệt, tab ẩn: được duyệt thì lời mời tự hiện', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const hidden = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden')
  let current = live({ session: null, speaking: asked })
  mockApi({ [ATT]: () => state(current)(), [`${ATT}/speaking`]: questions })
  renderAt(PATH)
  await screen.findByText('Đang chờ giáo viên duyệt')
  act(() => { window.dispatchEvent(new Event('visibilitychange')) })
  current = live({ session: null, speaking: { invited: true, roomUrl: null, requested: false } })
  await act(() => vi.advanceTimersByTimeAsync(10_500))
  expect(await screen.findByText(/Giáo viên sẽ hướng dẫn/)).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Bỏ yêu cầu' })).not.toBeInTheDocument()
  hidden.mockRestore()
})

test('chờ ca: giờ ca và đổi ca, không có giờ làm Viết', async () => {
  const u = userEvent.setup()
  mockApi({ [ATT]: state(live({ stage: 'WAITING', speaking: idle })), [`${ATT}/sessions`]: () => json(200, []), [`${ATT}/speaking`]: questions })
  renderAt(PATH)
  expect(await screen.findByRole('heading', { name: 'Chờ tới ca thi Nói' })).toBeInTheDocument()
  expect(screen.getByText('08:00 · giáo viên sẽ mời bạn vào phòng')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Làm Viết ngay' })).not.toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Đổi ca' }))
  expect(await screen.findByRole('heading', { name: 'Chọn ca thi Nói' })).toBeInTheDocument()
})

test('trước khi nộp Viết: không gọi đề Nói, không chọn ca', async () => {
  const calls = mockApi({ [ATT]: state(live({ stage: 'READY', session: null, speaking: null })) })
  renderAt(PATH)
  await screen.findByRole('button', { name: 'Làm Viết ngay' })
  expect(screen.getAllByText('Chưa thi')).toHaveLength(2)
  expect(screen.queryByRole('button', { name: 'Xin thi ngay' })).not.toBeInTheDocument()
  expect(calls).not.toContain(`${ATT}/speaking`)
  expect(calls).not.toContain(`${ATT}/sessions`)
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
