import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { loadLive, loadWritingLocal, saveLive, saveLocal, saveResultRef, saveWritingLocal } from './store'
import type { Live, PlacementResult } from './types'

// D-262 đợt 2, D-263: các chặng của lượt làm bằng link (đặc tả 17.4–17.6).
const PATH = '/kiem-tra-dau-vao'
const ATT = '/api/placement/attempts/7'
const err = (status: number, code: string) => json(status, { error: { code, message: `lỗi ${code}` } })
const session = { id: 3, startsAt: '2026-12-27T01:00:00Z', entryUntil: '2026-12-27T01:15:00Z' }
const live = (over: Partial<Live> = {}): Live => ({
  stage: 'CHOOSE_SESSION', code: 'ABCD2345', session: null, sessionIssue: null, writingRemainingSec: null,
  writingTimeLimitSec: 3600, serverNow: '2026-12-26T00:00:00Z', refreshSec: 10, ...over,
})
const result: PlacementResult = {
  attemptId: 7, testId: 1, testTitle: 'IELTS đủ kỹ năng', kind: 'IELTS', submittedAt: 'x', overallBand: null, overallLevel: null, recommendedCourse: null,
  skills: { READING: { correct: 2, total: 3, percent: 66.67, band: 5.5, level: null } }, pendingSkills: ['WRITING'], manualSkills: {},
}
const state = (l: Live, r: PlacementResult = result) => () => json(200, { status: 'SUBMITTED', remainingSec: 0, result: r, live: l })
const slots = () => json(200, [{ ...session, seatsLeft: 4 }])
const writing = (over = {}) => () => json(200, {
  deadlineAt: 'x', remainingSec: 3600, timeLimitSec: 3600, groups: [], draft: [],
  questions: [{ id: 21, skill: 'WRITING', type: 'WRITING', prompt: 'Describe the chart', payload: { task: 'Viết báo cáo', requiredWords: 150, ieltsTask: 'TASK1' } }], ...over,
})
const guest = () => { saveLive({ attemptId: 7, guestToken: 'tok' }); saveResultRef({ attemptId: 7, guestToken: 'tok' }) } // cùng tab
const token = (init?: RequestInit) => new Headers(init?.headers).get('X-Placement-Token')

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  sessionStorage.clear()
})
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); vi.unstubAllGlobals() })

const info = { testId: 1, title: 'IELTS đủ kỹ năng', kind: 'IELTS', questionCount: 30, timeLimitSec: 2400, questionsBySkill: { READING: 30, WRITING: 2 }, writingTimeLimitSec: 3600 }
async function fill(u: ReturnType<typeof userEvent.setup>) {
  await u.type(await screen.findByLabelText('Họ và tên'), 'Nguyễn An')
  await u.type(screen.getByLabelText('Số điện thoại'), '0912345678')
  await u.click(screen.getByRole('button', { name: 'Bắt đầu' }))
}

test('link: vào thẳng form, gửi linkToken, bỏ link khỏi URL, giữ id và token trên máy', async () => {
  const u = userEvent.setup()
  const start = vi.fn((_: unknown) => json(201, { attemptId: 7, guestToken: 'tok', title: 'x', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 900, remainingSec: 900, live: true, questions: [{ id: 11, skill: 'READING', type: 'CHOICE_ONE', prompt: 'Chọn', payload: null, choices: [{ id: 1, label: 'A', content: 'Alpha' }] }] }))
  const calls = mockApi({ '/api/placement/links/resolve': () => json(200, info), '/api/placement/attempts': start })
  const router = renderAt(`${PATH}?link=SECRET`)
  expect(await screen.findByText('Làm Viết ngay sau phần này.')).toBeInTheDocument()
  expect(screen.queryByText('Đã có mã dự thi?')).not.toBeInTheDocument()
  await fill(u)
  expect(await screen.findByRole('heading', { name: 'Reading Part 1' })).toBeInTheDocument()
  expect(start.mock.calls[0][0]).toMatchObject({ testId: 1, linkToken: 'SECRET' })
  expect(router.state.location.search).toBe('')
  expect(loadLive()).toEqual({ attemptId: 7, guestToken: 'tok' })
  expect(JSON.stringify({ ...localStorage })).not.toContain('SECRET')
  expect(calls).not.toContain('/api/placement/tests')
})

test('link hỏng: báo hết hiệu lực, làm bài không cần link', async () => {
  const u = userEvent.setup()
  mockApi({
    '/api/placement/links/resolve': () => err(404, 'placement_link_invalid'),
    '/api/placement/tests': () => json(200, [{ id: 1, ...info, questionsBySkill: { READING: 30 } }]),
  })
  const router = renderAt(`${PATH}?link=BAD`)
  expect(await screen.findByRole('heading', { name: 'Link không còn hiệu lực' })).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Làm bài không cần link' }))
  expect(await screen.findByRole('link', { name: 'Đã có mã dự thi?' })).toBeInTheDocument()
  expect(router.state.location.search).toBe('')
})

test('sau khi nộp Viết, chọn ca: band từng kỹ năng, chưa có band tổng, mã; ca đầy thì báo và nạp lại; chọn được thì sang chờ; đổi ca', async () => {
  const u = userEvent.setup()
  guest()
  let current = live()
  const slotsCall = vi.fn(slots)
  let full = true
  mockApi({
    [ATT]: () => state(current)(),
    [`${ATT}/sessions`]: slotsCall,
    [`${ATT}/session`]: () => {
      if (full) return err(409, 'placement_session_full')
      current = live({ stage: 'WAITING', session })
      return json(200, {})
    },
  })
  renderAt(PATH)
  expect(await screen.findByText('Band 5.5')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Thi Nói' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Hoặc chọn ca' })).toBeInTheDocument()
  expect(screen.queryByLabelText('Band tổng')).not.toBeInTheDocument()
  expect(screen.getByText('Giáo viên đang chấm bài')).toBeInTheDocument()
  expect(screen.getByText('ABCD2345')).toBeInTheDocument()
  const pick = await screen.findByRole('button', { name: /^Chọn ca 08:00/ })
  expect(screen.getByText('08:00 · còn 4 chỗ')).toBeInTheDocument()
  expect(screen.queryByText(/vào thi đến|08:15/)).not.toBeInTheDocument()
  await u.click(pick)
  expect(await screen.findByText('Ca đã đủ người, hãy chọn ca khác.')).toBeInTheDocument()
  expect(slotsCall).toHaveBeenCalledTimes(2)
  full = false
  await u.click(screen.getByRole('button', { name: /^Chọn ca 08:00/ }))
  expect(await screen.findByRole('heading', { name: 'Chờ tới ca thi Nói' })).toHaveFocus()
  expect(screen.getByRole('button', { name: 'Xin thi ngay' })).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Đổi ca' }))
  expect(await screen.findByRole('button', { name: /^Đã chọn ca 08:00/ })).toBeDisabled()
  expect(document.querySelectorAll('a[href^="/dang-"]')).toHaveLength(0)
})

test.each([['CANCELLED', 'Ca thi đã bị hủy. Hãy chọn ca khác.'], ['DECLINED', 'Giáo viên chưa thi ngay được. Hãy chọn ca.']] as const)('sessionIssue %s', async (issue, text) => {
  guest()
  mockApi({ [ATT]: state(live({ sessionIssue: issue })), [`${ATT}/sessions`]: () => json(200, []) })
  renderAt(PATH)
  expect(await screen.findByText(text)).toBeInTheDocument()
  expect(await screen.findByText(/Chưa có ca thi/)).toBeInTheDocument()
})

test('chờ tự sang tới giờ theo serverNow, không theo đồng hồ máy; không phải bài của tôi thì xóa', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  vi.setSystemTime(new Date('2030-01-01T00:00:00Z'))
  const u = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
  guest()
  let current = live({ stage: 'WAITING', session, serverNow: '2026-12-27T00:59:57Z', refreshSec: 600 })
  mockApi({ [ATT]: () => state(current)(), '/api/placement/tests': () => json(200, []) })
  renderAt(PATH)
  await screen.findByRole('heading', { name: 'Chờ tới ca thi Nói' })
  current = live({ stage: 'SPEAKING', session, serverNow: '2026-12-27T01:00:00Z', speaking: { invited: false, roomUrl: null, requested: false } })
  await act(() => vi.advanceTimersByTimeAsync(4000))
  expect(await screen.findByText('Chờ giáo viên mời thi Nói')).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Không phải bài của tôi' }))
  expect(loadLive()).toBeNull()
  expect(await screen.findByRole('heading', { name: 'Chưa có đề kiểm tra' })).toBeInTheDocument()
})

test('phần tự chấm xong: làm Viết ngay, không cần ca; mã rồi kết quả; không gọi ca hay đề Nói', async () => {
  guest()
  const calls = mockApi({ [ATT]: state(live({ stage: 'READY' })) })
  renderAt(PATH)
  expect(await screen.findByRole('heading', { name: 'Phần Viết' })).toBeInTheDocument()
  expect(screen.getByText('60 phút')).toBeInTheDocument()
  expect(screen.getByText('Đồng hồ chạy khi bạn bấm bắt đầu.')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Làm Viết ngay' })).toBeEnabled()
  const text = document.body.textContent!
  expect(text.indexOf('Làm Viết ngay')).toBeLessThan(text.indexOf('ABCD2345'))
  expect(text.indexOf('ABCD2345')).toBeLessThan(text.indexOf('Band 5.5'))
  expect(screen.getByText('Chưa thi')).toBeInTheDocument()
  expect(calls).not.toContain(`${ATT}/sessions`)
  expect(calls).not.toContain(`${ATT}/speaking`)
})

test('viết: bắt đầu, đếm từ, nộp có hỏi lại, xóa bản trên máy, chờ chấm', async () => {
  const u = userEvent.setup()
  guest()
  let current = live({ stage: 'READY' })
  const submit = vi.fn((_: unknown, init?: RequestInit) => {
    expect(token(init)).toBe('tok')
    current = live({ stage: 'GRADING', session })
    return json(200, {})
  })
  mockApi({ [ATT]: () => state(current)(), [`${ATT}/writing/start`]: writing(), [`${ATT}/writing/draft`]: () => json(200, { remainingSec: 3500 }), [`${ATT}/writing/submit`]: submit })
  renderAt(PATH)
  await u.click(await screen.findByRole('button', { name: 'Làm Viết ngay' }))
  expect(await screen.findByText('Task 1')).toBeInTheDocument()
  await u.type(screen.getByRole('textbox', { name: 'Bài viết, Bài 1' }), 'one two three')
  expect(screen.getByText('3/150 từ')).toBeInTheDocument()
  expect(loadWritingLocal(7)).toEqual({ texts: { 21: 'one two three' }, pending: true })
  await u.click(screen.getByRole('button', { name: 'Nộp bài' }))
  expect(submit).not.toHaveBeenCalled()
  await u.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
  expect(await screen.findByText('Giáo viên đang chấm bài')).toBeInTheDocument()
  expect(submit.mock.calls[0][0]).toEqual({ answers: [{ questionId: 21, text: 'one two three' }] })
  expect(loadWritingLocal(7)).toBeNull()
})

test('tải lại lúc đang viết: chữ chưa gửi trên máy thắng nháp máy chủ và được gửi lại', async () => {
  guest()
  saveWritingLocal(7, { 21: 'bản trên máy' }, true)
  const draft = vi.fn((_: unknown) => json(200, { remainingSec: 100 }))
  mockApi({ [ATT]: state(live({ stage: 'WRITING', session })), [`${ATT}/writing/start`]: writing({ draft: [{ questionId: 21, text: 'bản cũ' }] }), [`${ATT}/writing/draft`]: draft })
  renderAt(PATH)
  expect(await screen.findByRole('textbox')).toHaveValue('bản trên máy')
  await waitFor(() => expect(draft).toHaveBeenCalled())
  await waitFor(() => expect(loadWritingLocal(7)?.pending).toBe(false))
})

test('mất mạng lúc nộp: giữ trên máy, có mạng thì gửi', async () => {
  const u = userEvent.setup()
  guest()
  let offline = true
  let current = live({ stage: 'WRITING', session })
  const submit = vi.fn(() => {
    if (offline) throw new TypeError('Failed to fetch')
    current = live({ stage: 'GRADING', session })
    return json(200, {})
  })
  mockApi({ [ATT]: () => state(current)(), [`${ATT}/writing/start`]: writing(), [`${ATT}/writing/submit`]: submit })
  renderAt(PATH)
  await u.type(await screen.findByRole('textbox'), 'abc')
  await u.click(screen.getByRole('button', { name: 'Nộp bài' }))
  await u.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
  expect(await screen.findByText('Mất mạng: bài sẽ được nộp khi có mạng.')).toBeInTheDocument()
  expect(loadWritingLocal(7)?.texts).toEqual({ 21: 'abc' })
  offline = false
  await act(async () => { window.dispatchEvent(new Event('online')) })
  expect(await screen.findByText('Giáo viên đang chấm bài')).toBeInTheDocument()
})

test('hết giờ tự nộp', async () => {
  guest()
  let current = live({ stage: 'WRITING', session })
  const submit = vi.fn(() => { current = live({ stage: 'GRADING', session }); return json(200, {}) })
  mockApi({ [ATT]: () => state(current)(), [`${ATT}/writing/start`]: writing({ remainingSec: 1 }), [`${ATT}/writing/submit`]: submit })
  renderAt(PATH)
  expect(await screen.findByText('Giáo viên đang chấm bài', undefined, { timeout: 4000 })).toBeInTheDocument()
  expect(submit).toHaveBeenCalledTimes(1)
})

test('token hết hiệu lực giữa chừng: ngừng gửi, giữ bài, nhập lại mã', async () => {
  const u = userEvent.setup()
  guest()
  const draft = vi.fn(() => err(404, 'attempt_not_found'))
  mockApi({ [ATT]: state(live({ stage: 'WRITING', session })), [`${ATT}/writing/start`]: writing(), [`${ATT}/writing/draft`]: draft })
  const router = renderAt(PATH)
  await u.type(await screen.findByRole('textbox'), 'giữ lại')
  expect(await screen.findByRole('heading', { name: 'Bài đã mở trên máy khác' }, { timeout: 4000 })).toBeInTheDocument()
  expect(loadWritingLocal(7)?.texts).toEqual({ 21: 'giữ lại' })
  await u.click(screen.getByRole('button', { name: 'Nhập lại mã' }))
  expect(await screen.findByRole('heading', { name: 'Vào thi bằng mã' })).toBeInTheDocument()
  expect(router.state.location.search).toBe('?vao-thi=1')
  expect(loadLive()).toBeNull()
  expect(loadWritingLocal(7)?.texts).toEqual({ 21: 'giữ lại' })
})

test('điểm tự hiện khi làm mới, nhận xét là chữ thuần giữ xuống dòng', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  guest()
  let res = state(live({ stage: 'GRADING', session }))
  mockApi({ [ATT]: () => res() })
  renderAt(PATH)
  expect(await screen.findByText('Giáo viên đang chấm bài')).toBeInTheDocument()
  res = state(live({ stage: 'DONE', session }), { ...result, overallBand: 6, pendingSkills: [], manualSkills: { WRITING: { band: 6.5, comment: 'Tốt <b>lắm</b>\nDòng hai' } } })
  await act(() => vi.advanceTimersByTimeAsync(10_500))
  expect(await screen.findByText('Band 6.5')).toBeInTheDocument()
  expect(screen.getByLabelText('Band tổng')).toBeInTheDocument()
  expect(screen.getByText(/Tốt <b>lắm<\/b>/)).toHaveClass('whitespace-pre-line')
  expect(screen.queryByText('ABCD2345')).not.toBeInTheDocument()
})

test('nhập mã: sai thì một câu chung; bài của tài khoản thì có link đăng nhập; đúng thì vào bài', async () => {
  const u = userEvent.setup()
  let reply = () => err(404, 'placement_code_invalid')
  const resume = vi.fn((_: unknown) => reply())
  mockApi({ '/api/placement/resume': resume, [ATT]: state(live()), [`${ATT}/sessions`]: slots })
  const router = renderAt(`${PATH}?vao-thi=1`)
  await u.type(await screen.findByLabelText('Số điện thoại'), '0912 345 678')
  await u.type(screen.getByLabelText('Mã dự thi'), 'abcd-23 45')
  await u.click(screen.getByRole('button', { name: 'Vào thi' }))
  expect(await screen.findByText('Số điện thoại hoặc mã không đúng.')).toBeInTheDocument()
  expect(resume.mock.calls[0][0]).toEqual({ phone: '0912345678', code: 'ABCD2345' })
  reply = () => err(409, 'placement_login_required')
  await u.click(screen.getByRole('button', { name: 'Vào thi' }))
  expect(await screen.findByRole('link', { name: 'Đăng nhập để vào thi' })).toHaveAttribute('href', '/dang-nhap?next=%2Fkiem-tra-dau-vao')
  reply = () => json(200, { attemptId: 7, guestToken: 'new' })
  await u.click(screen.getByRole('button', { name: 'Vào thi' }))
  expect(await screen.findByRole('heading', { name: 'Hoặc chọn ca' })).toBeInTheDocument()
  expect(loadLive()).toEqual({ attemptId: 7, guestToken: 'new' })
  expect(router.state.location.search).toBe('')
  expect(JSON.stringify({ ...localStorage })).not.toMatch(/ABCD2345|0912/)
})

test('học viên: hỏi my-live và vào lại bằng Bearer, khóa gợi ý ghi Tạm tính; không lưu gì trên máy', async () => {
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/placement/my-live': () => json(200, { attemptId: 7 }),
    [ATT]: state(live({ stage: 'GRADING', session }), { ...result, recommendedCourse: { courseId: 3, slug: 'ielts', title: 'IELTS 5.5' } }),
    '/api/me/courses': () => json(200, []),
  })
  renderAt(PATH)
  expect(await screen.findByText('Tạm tính')).toBeInTheDocument()
  expect(screen.getByText('IELTS 5.5')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Không phải bài của tôi' })).not.toBeInTheDocument()
  expect(localStorage.length).toBe(0)
})

test('khách giữ lượt dở của phần tự chấm vẫn thấy nút tiếp tục như cũ', async () => {
  guest()
  saveLocal({ attemptId: 7, guestToken: 'tok', submitted: false, answers: {}, deadlineMs: Date.now() + 60_000, started: { attemptId: 7, title: 'x', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 60, remainingSec: 60, questions: [], live: true } })
  mockApi({})
  renderAt(PATH)
  expect(await screen.findByRole('button', { name: 'Tiếp tục bài đang làm' })).toBeInTheDocument()
})

test('vào lại bằng mã: chữ cũ chưa gửi trên máy này không đè bài đã viết tiếp ở máy khác', async () => {
  const u = userEvent.setup()
  saveWritingLocal(7, { 21: 'bản cũ' }, true)
  const drafts = vi.fn(() => json(200, { remainingSec: 3000 }))
  mockApi({
    '/api/placement/resume': () => json(200, { attemptId: 7, guestToken: 'tok2' }),
    [ATT]: state(live({ stage: 'WRITING' })),
    [`${ATT}/writing/start`]: writing({ draft: [{ questionId: 21, text: 'bản mới hơn' }] }),
    [`${ATT}/writing/draft`]: drafts,
  })
  renderAt(`${PATH}?vao-thi=1`)
  await u.type(await screen.findByLabelText('Số điện thoại'), '0912345678')
  await u.type(screen.getByLabelText('Mã dự thi'), 'ABCD2345')
  await u.click(screen.getByRole('button', { name: 'Vào thi' }))
  expect(await screen.findByLabelText('Bài viết, Bài 1')).toHaveValue('bản mới hơn')
  expect(drafts).not.toHaveBeenCalled()
})
