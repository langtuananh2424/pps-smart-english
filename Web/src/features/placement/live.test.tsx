import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { ATT, attempt, err, guest, live, paper, PATH, result, speakingSet, step } from './liveFixtures'
import { loadLive, loadStepDraft, saveLocal, saveStepDraft } from './store'
import type { Live, PlacementResult } from './types'

// D-263: lượt làm bằng link đi từng phần (đặc tả 17.2, 17.5, 17.6).
beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  sessionStorage.clear()
})
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); vi.unstubAllGlobals() })

const info = {
  testId: 1, title: 'IELTS đủ kỹ năng', kind: 'IELTS', sessionName: 'Ca sáng',
  steps: [{ skill: 'SPEAKING', questionCount: 2, timeLimitSec: null }, { skill: 'LISTENING', questionCount: 8, timeLimitSec: 1800 }, { skill: 'WRITING', questionCount: 2, timeLimitSec: 3600 }],
}
const textOf = (el: HTMLElement) => el.textContent!.replace(/\s+/g, ' ')
const bar = () => within(screen.getByRole('list', { name: 'Tiến trình bài thi' })).getAllByRole('listitem').map((li) => textOf(li))
async function fill(u: ReturnType<typeof userEvent.setup>) {
  await u.type(await screen.findByLabelText('Họ và tên'), 'Nguyễn An')
  await u.type(screen.getByLabelText('Số điện thoại'), '0912345678')
  await u.click(screen.getByRole('button', { name: 'Bắt đầu' }))
}

// Máy chủ giả đi theo thứ tự cho trước: mỗi lần nộp hoặc xong Nói thì sang phần kế.
function server(order: string[], extra: Record<string, () => Response> = {}) {
  const done: string[] = []
  let res: PlacementResult | null = null
  const now = (): Live => {
    const next = order.find((s) => !done.includes(s)) ?? null
    const stage = !next ? 'GRADING' : next === 'SPEAKING' ? 'SPEAKING' : 'READY'
    return live(stage, next, done, { speaking: next === 'SPEAKING' || (!next && done.includes('SPEAKING')) ? { roomUrl: 'https://meet.example.com/abc' } : null }, order)
  }
  const finish = (skill: string) => () => {
    done.push(skill)
    if (skill !== 'SPEAKING' && skill !== 'WRITING') res = result({ skills: { ...res?.skills, [skill]: { correct: 6, total: 8, percent: 75, band: 6, level: null } } })
    return json(200, attempt(now(), res))
  }
  const handlers: Record<string, () => Response> = {
    [ATT]: () => json(200, attempt(now(), res)),
    [`${ATT}/speaking`]: speakingSet,
    [`${ATT}/speaking/finish`]: finish('SPEAKING'),
    ...Object.fromEntries(order.flatMap((s) => [[`${step(s)}/start`, paper(s)], [`${step(s)}/draft`, () => json(200, { remainingSec: 1700 })], [`${step(s)}/submit`, finish(s)]])),
    ...extra,
  }
  return handlers
}

async function takeAuto(u: ReturnType<typeof userEvent.setup>, title: string, name: string) {
  await screen.findByRole('heading', { name: `Phần ${name}` })
  await u.click(screen.getByRole('button', { name: 'Bắt đầu' }))
  await waitFor(() => expect(screen.getByRole('heading', { name: `${title} Part 1` })).toHaveFocus())
  await u.click(screen.getByRole('radio', { name: /Alpha/ }))
  await u.click(screen.getByRole('button', { name: `Nộp ${name}` }))
  const dialog = screen.getByRole('alertdialog')
  expect(within(dialog).getByText('Nộp rồi không quay lại phần này.')).toBeInTheDocument()
  await u.click(within(dialog).getByRole('button', { name: `Nộp ${name}` }))
}
async function takeWriting(u: ReturnType<typeof userEvent.setup>) {
  await screen.findByRole('heading', { name: 'Phần Viết' })
  await u.click(screen.getByRole('button', { name: 'Bắt đầu' }))
  await u.type(await screen.findByRole('textbox', { name: 'Bài viết, Bài 1' }), 'one two three')
  expect(screen.getByText('3/150 từ')).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Nộp Viết' }))
  await u.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Nộp Viết' }))
}
async function takeSpeaking(u: ReturnType<typeof userEvent.setup>, label: string) {
  await waitFor(() => expect(screen.getByRole('heading', { name: 'Thi Nói' })).toHaveFocus())
  await screen.findByRole('region', { name: 'Đề Nói' })
  await u.click(screen.getByRole('button', { name: label }))
  await u.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: label }))
}

test('link: form ghi các phần theo thứ tự và số phút, gửi linkToken, bỏ link khỏi URL, chỉ giữ id và token', async () => {
  const u = userEvent.setup()
  const start = vi.fn((_: unknown) => json(201, { attemptId: 7, guestToken: 'tok', live: true }))
  const calls = mockApi({ ...server(['SPEAKING', 'LISTENING', 'WRITING']), '/api/placement/links/resolve': () => json(200, info), '/api/placement/attempts': start })
  const router = renderAt(`${PATH}?link=SECRET`)
  const list = await screen.findByRole('list', { name: 'Các phần theo thứ tự' })
  expect(within(list).getAllByRole('listitem').map((li) => textOf(li))).toEqual(['1. NóiThi với giáo viên', '2. Nghe30 phút', '3. Viết60 phút'])
  expect(screen.queryByText('Đã có mã dự thi?')).not.toBeInTheDocument()
  await fill(u)
  expect(await screen.findByRole('heading', { name: 'Thi Nói' })).toHaveFocus()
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
    '/api/placement/tests': () => json(200, [{ id: 1, kind: 'IELTS', title: 'x', questionCount: 30, timeLimitSec: 2400, questionsBySkill: { READING: 30 } }]),
  })
  const router = renderAt(`${PATH}?link=BAD`)
  expect(await screen.findByRole('heading', { name: 'Link không còn hiệu lực' })).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Làm bài không cần link' }))
  expect(await screen.findByRole('link', { name: 'Đã có mã dự thi?' })).toBeInTheDocument()
  expect(router.state.location.search).toBe('')
})

test('trọn lượt thứ tự mặc định: Nói → Nghe → Đọc → Viết, band hiện ngay sau phần tự chấm', async () => {
  const u = userEvent.setup()
  guest()
  const calls = mockApi(server(['SPEAKING', 'LISTENING', 'READING', 'WRITING']))
  renderAt(PATH)
  await screen.findByRole('heading', { name: 'Thi Nói' })
  expect(bar()).toEqual(['1. Nói, đang làm', '2. Nghe, chưa làm', '3. Đọc, chưa làm', '4. Viết, chưa làm'])
  expect(calls).not.toContain(`${step('LISTENING')}/start`)
  await takeSpeaking(u, 'Đã thi xong, làm tiếp')
  await takeAuto(u, 'Listening', 'Nghe')
  expect(await screen.findByText('Đã nộp Nghe. Band 6.0 · Đúng 6/8 câu')).toBeInTheDocument()
  expect(bar().slice(0, 3)).toEqual(['✓ Nói, đã xong', '✓ Nghe, đã xong', '3. Đọc, đang làm'])
  expect(loadStepDraft(7, 'LISTENING')).toBeNull()
  await takeAuto(u, 'Reading', 'Đọc')
  await takeWriting(u)
  expect(await screen.findByRole('heading', { name: 'Đã làm xong các phần' })).toHaveFocus()
  expect(screen.getByText('Giáo viên đang chấm bài')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Vào phòng' })).toBeInTheDocument()
  expect(screen.getByText('ABCD2345')).toBeInTheDocument()
  expect(Object.keys(localStorage).filter((k) => /\.(listening|reading|writing)/.test(k))).toEqual([])
  expect(document.querySelectorAll('a[href^="/dang-"]')).toHaveLength(0)
})

test('thứ tự khác: Viết trước, Nói cuối (nút chỉ còn "Đã thi xong")', async () => {
  const u = userEvent.setup()
  guest()
  mockApi(server(['WRITING', 'LISTENING', 'SPEAKING']))
  renderAt(PATH)
  await takeWriting(u)
  expect(await screen.findByText('Đã nộp Viết.')).toBeInTheDocument()
  await takeAuto(u, 'Listening', 'Nghe')
  await screen.findByRole('heading', { name: 'Thi Nói' })
  expect(screen.getByText('Đã nộp Nghe. Band 6.0 · Đúng 6/8 câu')).toBeInTheDocument()
  expect(screen.queryByText('Đã thi xong, làm tiếp')).not.toBeInTheDocument()
  await takeSpeaking(u, 'Đã thi xong')
  expect(await screen.findByRole('heading', { name: 'Đã làm xong các phần' })).toBeInTheDocument()
})

test('chưa bắt đầu phần: số phút, đồng hồ chưa chạy, không gọi đề; bấm một lần gọi một lần', async () => {
  guest()
  const calls = mockApi(server(['LISTENING', 'SPEAKING']))
  renderAt(PATH)
  expect(await screen.findByRole('heading', { name: 'Phần Nghe' })).toHaveFocus()
  expect(screen.getByText('30 phút')).toBeInTheDocument()
  expect(screen.getByText('Đồng hồ chạy khi bạn bấm bắt đầu.')).toBeInTheDocument()
  expect(screen.getByText('ABCD2345')).toBeInTheDocument()
  expect(calls).toEqual(['/api/auth/refresh', ATT])
})

test('tải lại giữa phần tự chấm: lấy lại đề, thay đổi chưa gửi trên máy thắng và được gửi', async () => {
  guest()
  saveStepDraft(7, 'LISTENING', { 11: { choiceId: 111 } }, true)
  const draft = vi.fn((_: unknown) => json(200, { remainingSec: 100 }))
  const start = vi.fn(paper('LISTENING', { draft: [{ questionId: 11, answer: { choiceId: 110 } }] }))
  mockApi({ [ATT]: () => json(200, attempt(live('RUNNING', 'LISTENING'))), [`${step('LISTENING')}/start`]: start, [`${step('LISTENING')}/draft`]: draft })
  renderAt(PATH)
  expect(await screen.findByRole('radio', { name: /Beta/ })).toHaveAttribute('aria-checked', 'true')
  expect(start).toHaveBeenCalledTimes(1)
  await waitFor(() => expect(draft).toHaveBeenCalled())
  expect(draft.mock.calls[0][0]).toEqual({ answers: [{ questionId: 11, answer: { choiceId: 111 } }] })
})

test('tải lại lúc đang viết: chữ chưa gửi trên máy thắng nháp máy chủ và được gửi lại', async () => {
  guest()
  saveStepDraft(7, 'WRITING', { 21: 'bản trên máy' }, true)
  const draft = vi.fn((_: unknown) => json(200, { remainingSec: 100 }))
  mockApi({ [ATT]: () => json(200, attempt(live('RUNNING', 'WRITING'))), [`${step('WRITING')}/start`]: paper('WRITING', { draft: [{ questionId: 21, text: 'bản cũ' }] }), [`${step('WRITING')}/draft`]: draft })
  renderAt(PATH)
  expect(await screen.findByRole('textbox')).toHaveValue('bản trên máy')
  await waitFor(() => expect(draft).toHaveBeenCalled())
  await waitFor(() => expect(loadStepDraft(7, 'WRITING')?.pending).toBe(false))
})

test('mất mạng lúc nộp phần: giữ trên máy, có mạng thì gửi', async () => {
  const u = userEvent.setup()
  guest()
  let offline = true
  let current = live('RUNNING', 'WRITING')
  const submit = vi.fn(() => {
    if (offline) throw new TypeError('Failed to fetch')
    current = live('GRADING', null, ['WRITING'])
    return json(200, attempt(current))
  })
  mockApi({ [ATT]: () => json(200, attempt(current)), [`${step('WRITING')}/start`]: paper('WRITING'), [`${step('WRITING')}/submit`]: submit })
  renderAt(PATH)
  await u.type(await screen.findByRole('textbox'), 'abc')
  await u.click(screen.getByRole('button', { name: 'Nộp Viết' }))
  await u.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Nộp Viết' }))
  expect(await screen.findByText('Mất mạng: bài sẽ được nộp khi có mạng.')).toBeInTheDocument()
  expect(loadStepDraft(7, 'WRITING')?.value).toEqual({ 21: 'abc' })
  offline = false
  await act(async () => { window.dispatchEvent(new Event('online')) })
  expect(await screen.findByRole('heading', { name: 'Đã làm xong các phần' })).toBeInTheDocument()
})

test.each(['LISTENING', 'WRITING'])('hết giờ tự nộp phần %s', async (skill) => {
  guest()
  let current = live('RUNNING', skill)
  const submit = vi.fn(() => { current = live('READY', 'READING', [skill]); return json(200, attempt(current)) })
  mockApi({ [ATT]: () => json(200, attempt(current)), [`${step(skill)}/start`]: paper(skill, { remainingSec: 1 }), [`${step(skill)}/submit`]: submit })
  renderAt(PATH)
  expect(await screen.findByRole('heading', { name: 'Phần Đọc' }, { timeout: 4000 })).toBeInTheDocument()
  expect(submit).toHaveBeenCalledTimes(1)
})

test.each(['LISTENING', 'WRITING'])('máy chủ đã tự nộp phần %s (409 placement_step_closed): đọc lại trạng thái, không báo lỗi', async (skill) => {
  const u = userEvent.setup()
  guest()
  let current = live('RUNNING', skill)
  mockApi({
    [ATT]: () => json(200, attempt(current)),
    [`${step(skill)}/start`]: paper(skill),
    [`${step(skill)}/submit`]: () => { current = live('READY', 'READING', [skill]); return err(409, 'placement_step_closed') },
  })
  renderAt(PATH)
  await u.click(await screen.findByRole('button', { name: `Nộp ${skill === 'WRITING' ? 'Viết' : 'Nghe'}` }))
  await u.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: /Nộp|Vẫn nộp/ }))
  expect(await screen.findByRole('heading', { name: 'Phần Đọc' })).toBeInTheDocument()
  expect(screen.queryByText('lỗi placement_step_closed')).not.toBeInTheDocument()
})

test.each(['LISTENING', 'WRITING'])('token hết hiệu lực giữa phần %s: ngừng gửi, giữ bài, nhập lại mã', async (skill) => {
  const u = userEvent.setup()
  guest()
  mockApi({ [ATT]: () => json(200, attempt(live('RUNNING', skill))), [`${step(skill)}/start`]: paper(skill), [`${step(skill)}/draft`]: () => err(404, 'attempt_not_found') })
  const router = renderAt(PATH)
  if (skill === 'WRITING') await u.type(await screen.findByRole('textbox'), 'giữ lại')
  else await u.click(await screen.findByRole('radio', { name: /Alpha/ }))
  expect(await screen.findByRole('heading', { name: 'Bài đã mở trên máy khác' }, { timeout: 4000 })).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Nhập lại mã' }))
  expect(await screen.findByRole('heading', { name: 'Vào thi bằng mã' })).toBeInTheDocument()
  expect(router.state.location.search).toBe('?vao-thi=1')
  expect(loadLive()).toBeNull()
  expect(loadStepDraft(7, skill)).not.toBeNull()
})

test('đề của phần không còn câu: báo chưa sẵn sàng, thử lại được', async () => {
  guest()
  mockApi({ [ATT]: () => json(200, attempt(live('RUNNING', 'READING'))), [`${step('READING')}/start`]: () => err(409, 'placement_writing_unavailable') })
  renderAt(PATH)
  expect(await screen.findByRole('heading', { name: 'Đề Đọc chưa sẵn sàng' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Thử lại' })).toBeInTheDocument()
})

test('điểm tự hiện khi làm mới, nhận xét là chữ thuần giữ xuống dòng', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  guest()
  let body = attempt(live('GRADING', null, ['SPEAKING', 'LISTENING', 'READING', 'WRITING']), result())
  mockApi({ [ATT]: () => json(200, body) })
  renderAt(PATH)
  expect(await screen.findByText('Giáo viên đang chấm bài')).toBeInTheDocument()
  body = attempt(live('DONE', null, ['SPEAKING', 'LISTENING', 'READING', 'WRITING']), result({ overallBand: 6, pendingSkills: [], manualSkills: { WRITING: { band: 6.5, percent: null, level: null, comment: 'Tốt <b>lắm</b>\nDòng hai' } } }))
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
  mockApi({ '/api/placement/resume': resume, [ATT]: () => json(200, attempt(live('READY', 'READING', ['SPEAKING', 'LISTENING']))) })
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
  expect(await screen.findByRole('heading', { name: 'Phần Đọc' })).toBeInTheDocument()
  expect(loadLive()).toEqual({ attemptId: 7, guestToken: 'new' })
  expect(router.state.location.search).toBe('')
  expect(JSON.stringify({ ...localStorage })).not.toMatch(/ABCD2345|0912/)
})

test('vào lại bằng mã: bài cũ chưa gửi trên máy này không đè bài đã làm tiếp ở máy khác', async () => {
  const u = userEvent.setup()
  saveStepDraft(7, 'WRITING', { 21: 'bản cũ' }, true)
  const drafts = vi.fn(() => json(200, { remainingSec: 3000 }))
  mockApi({
    '/api/placement/resume': () => json(200, { attemptId: 7, guestToken: 'tok2' }),
    [ATT]: () => json(200, attempt(live('RUNNING', 'WRITING'))),
    [`${step('WRITING')}/start`]: paper('WRITING', { draft: [{ questionId: 21, text: 'bản mới hơn' }] }),
    [`${step('WRITING')}/draft`]: drafts,
  })
  renderAt(`${PATH}?vao-thi=1`)
  await u.type(await screen.findByLabelText('Số điện thoại'), '0912345678')
  await u.type(screen.getByLabelText('Mã dự thi'), 'ABCD2345')
  await u.click(screen.getByRole('button', { name: 'Vào thi' }))
  expect(await screen.findByLabelText('Bài viết, Bài 1')).toHaveValue('bản mới hơn')
  expect(drafts).not.toHaveBeenCalled()
})

test('học viên: hỏi my-live và vào lại bằng Bearer, khóa gợi ý ghi Tạm tính; không lưu gì trên máy', async () => {
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/placement/my-live': () => json(200, { attemptId: 7 }),
    [ATT]: () => json(200, attempt(live('GRADING', null, ['SPEAKING', 'LISTENING', 'READING', 'WRITING']), result({ recommendedCourse: { courseId: 3, slug: 'ielts', title: 'IELTS 5.5' } }))),
    '/api/me/courses': () => json(200, []),
  })
  renderAt(PATH)
  expect(await screen.findByText('Tạm tính')).toBeInTheDocument()
  expect(screen.getByText('IELTS 5.5')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Không phải bài của tôi' })).not.toBeInTheDocument()
  expect(localStorage.length).toBe(0)
})

test('khách giữ đề dở của lượt kiểu cũ (không chia phần) vẫn thấy nút tiếp tục', async () => {
  guest()
  saveLocal({ attemptId: 7, guestToken: 'tok', submitted: false, answers: {}, deadlineMs: Date.now() + 60_000, started: { attemptId: 7, title: 'x', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 60, remainingSec: 60, questions: [] } })
  mockApi({})
  renderAt(PATH)
  expect(await screen.findByRole('button', { name: 'Tiếp tục bài đang làm' })).toBeInTheDocument()
})
