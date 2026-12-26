import { act, cleanup, renderHook, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { clearLocal, loadLocal, saveLocal } from './store'
import type { PlacementResult, PlacementTest, Saved, Started } from './types'
import { RETRY_MS, useSyncedAnswers } from './useSyncedAnswers'

const err = (status: number, code: string, details?: object) => json(status, { error: { code, message: `lỗi ${code}`, details } })
const PATH = '/kiem-tra-dau-vao'
const INTRO = `${PATH}?dang=ielts&de=1`
const ielts: PlacementTest = { id: 1, kind: 'IELTS', title: 'IELTS 1', questionCount: 30, timeLimitSec: 2400, questionsBySkill: { READING: 20, GRAMMAR: 10 } }
const cefr: PlacementTest = { id: 3, kind: 'CEFR', title: 'CEFR 1', questionCount: 10, timeLimitSec: 600, questionsBySkill: { READING: 10 } }
const list = { '/api/placement/tests': () => json(200, [ielts, { ...ielts, id: 2, title: 'IELTS 2' }, cefr]) }
const question = { id: 11, skill: 'READING', type: 'CHOICE_ONE', prompt: 'Chọn đáp án đúng', payload: null, choices: [{ id: 1, label: 'A', content: 'Alpha' }, { id: 2, label: 'B', content: 'Beta' }] }
const started = (over: Partial<Started> = {}): Started => ({ attemptId: 7, live: false, guestToken: 'tok', title: 'Kiểm tra đầu vào', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 900, remainingSec: 900, questions: [question], ...over })
const result: PlacementResult = {
  attemptId: 7, testId: 1, testTitle: ielts.title, kind: 'IELTS', submittedAt: 'x', overallBand: 4.5, overallLevel: null, recommendedCourse: { courseId: 3, slug: 'pre-ielts', title: 'Pre IELTS' },
  skills: { READING: { correct: 2, total: 3, percent: 66.67, band: 5, level: null }, GRAMMAR: { correct: 1, total: 3, percent: 33.33, band: 3.5, level: null } },
}
const cefrGraded: PlacementResult = {
  ...result, testId: cefr.id, testTitle: cefr.title, kind: 'CEFR', overallBand: null, overallLevel: 'B1',
  skills: { READING: { correct: 2, total: 3, percent: 66.67, band: null, level: 'B2' }, GRAMMAR: { correct: 1, total: 3, percent: 33.33, band: null, level: 'A2' } },
}
const oldResult = { ...result, attemptId: 2, overallBand: 3 }
const latestOther = { ...result, testId: 2, testTitle: 'IELTS 2', attemptId: 8, overallBand: 7 }
const mineResponse = (...results: PlacementResult[]) => () => json(200, { result: results[0] ?? null, results })
const saved = (over: Partial<Saved> = {}): Saved => ({ attemptId: 7, guestToken: 'tok', submitted: false, started: started(), answers: {}, deadlineMs: Date.now() + 900_000, ...over })

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  sessionStorage.clear()
})

const PHONE = '0912345678'
const noAccountLinks = () => expect(screen.queryAllByRole('link', { name: /^Đăng (ký|nhập)$/ })).toEqual([])
async function begin(u: ReturnType<typeof userEvent.setup>, button = 'Bắt đầu') {
  const name = await screen.findByLabelText<HTMLInputElement>('Họ và tên')
  if (!name.value) await u.type(name, 'Nguyễn An')
  const phone = screen.getByLabelText('Số điện thoại')
  await u.clear(phone)
  await u.type(phone, PHONE)
  await u.click(screen.getByRole('button', { name: button }))
}

describe('store localStorage', () => {
  test('lưu, khôi phục và dọn theo attemptId', () => {
    saveLocal(saved({ answers: { 11: { choiceId: 1 } } }))
    expect(loadLocal()?.answers).toEqual({ 11: { choiceId: 1 } })
    expect(loadLocal()?.guestToken).toBe('tok')
    clearLocal(7)
    expect(loadLocal()).toBeNull()
    expect(localStorage.length).toBe(0)
  })

  test('dữ liệu hỏng hoặc storage lỗi thì không ném', () => {
    localStorage.setItem('pps.placement.current', '7')
    localStorage.setItem('pps.placement.7', '{hỏng')
    expect(loadLocal()).toBeNull()
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('full') })
    expect(() => saveLocal(saved())).not.toThrow()
    vi.restoreAllMocks()
  })
})

describe('useSyncedAnswers', () => {
  const online = (v: boolean) => vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(v)
  afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks() })

  test('lưu máy ngay, gửi nháp sau 2 giây không đổi', async () => {
    vi.useFakeTimers()
    const calls: { url: string; headers: Headers; body: string }[] = []
    vi.stubGlobal('fetch', async (url: string, init: RequestInit) => {
      calls.push({ url, headers: new Headers(init.headers), body: String(init.body) })
      return json(200, { remainingSec: 800 })
    })
    const s = saved()
    const { result: r } = renderHook(() => useSyncedAnswers(s, () => {}))
    act(() => r.current.setAnswers({ 11: { choiceId: 1 } }))
    expect(loadLocal()?.answers).toEqual({ 11: { choiceId: 1 } }) // chưa gửi server mà đã lưu máy
    expect(calls).toHaveLength(0)
    await act(() => vi.advanceTimersByTimeAsync(2000))
    expect(calls).toHaveLength(1)
    expect(calls[0].url).toBe('/api/placement/attempts/7/draft')
    expect(calls[0].headers.get('X-Placement-Token')).toBe('tok')
    expect(JSON.parse(calls[0].body)).toEqual({ answers: [{ questionId: 11, answer: { choiceId: 1 } }] })
    expect(r.current.status).toBe('saved')
  })

  test('mất mạng thì giữ trên máy, có mạng lại (sự kiện online) thì gửi', async () => {
    vi.useFakeTimers()
    const spy = online(false)
    const fetchMock = vi.fn(async () => json(200, { remainingSec: 700 }))
    vi.stubGlobal('fetch', fetchMock)
    const { result: r } = renderHook(() => useSyncedAnswers(saved(), () => {}))
    act(() => r.current.setAnswers({ 11: { choiceId: 2 } }))
    await act(() => vi.advanceTimersByTimeAsync(2000))
    expect(fetchMock).not.toHaveBeenCalled()
    expect(r.current.status).toBe('offline')
    expect(loadLocal()?.answers).toEqual({ 11: { choiceId: 2 } })
    spy.mockReturnValue(true)
    await act(async () => { window.dispatchEvent(new Event('online')) })
    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(r.current.status).toBe('saved')
  })

  test('lỗi mạng khi gửi thì thử lại sau một nhịp', async () => {
    vi.useFakeTimers()
    let n = 0
    vi.stubGlobal('fetch', async () => { if (n++ === 0) throw new TypeError('Failed to fetch'); return json(200, { remainingSec: 600 }) })
    const { result: r } = renderHook(() => useSyncedAnswers(saved(), () => {}))
    act(() => r.current.setAnswers({ 11: { choiceId: 1 } }))
    await act(() => vi.advanceTimersByTimeAsync(2000))
    expect(r.current.status).toBe('offline')
    await act(() => vi.advanceTimersByTimeAsync(RETRY_MS))
    expect(r.current.status).toBe('saved')
  })

  test('server báo hết giờ thì gọi onClosed', async () => {
    vi.useFakeTimers()
    vi.stubGlobal('fetch', async () => err(409, 'attempt_time_up'))
    const closed = vi.fn()
    const { result: r } = renderHook(() => useSyncedAnswers(saved(), closed))
    act(() => r.current.setAnswers({ 11: { choiceId: 1 } }))
    await act(() => vi.advanceTimersByTimeAsync(2000))
    expect(closed).toHaveBeenCalled()
  })
})

describe('màn Kiểm tra đầu vào', () => {
  const answerAndSubmit = async (u: ReturnType<typeof userEvent.setup>) => {
    await u.click(await screen.findByRole('radio', { name: /Alpha/ }))
    await u.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await u.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
  }

  test('giới thiệu hiện số câu, thời gian và kỹ năng của đề, chưa tạo lượt', async () => {
    const calls = mockApi(list)
    renderAt(INTRO)

    expect(await screen.findByText('30 câu')).toBeInTheDocument()
    expect(screen.getByText('40 phút')).toBeInTheDocument()
    expect(screen.getByText('Đọc · Ngữ pháp')).toBeInTheDocument()
    expect(screen.queryByText('Nghe · Đọc · Ngữ pháp')).not.toBeInTheDocument()
    expect(calls).not.toContain('/api/placement/attempts')
  })

  test('chọn dạng → chọn đúng đề → bắt đầu gửi testId', async () => {
    const u = userEvent.setup()
    const start = vi.fn(() => json(201, started()))
    mockApi({ ...list, '/api/placement/attempts': start })
    const router = renderAt(PATH)

    await u.click(await screen.findByRole('link', { name: /IELTS.*2 đề/ }))
    expect(router.state.location.search).toBe('?dang=ielts')
    expect(screen.queryByText(cefr.title)).not.toBeInTheDocument()
    await u.click(screen.getByRole('link', { name: /^IELTS 2/ }))
    expect(router.state.location.search).toBe('?dang=ielts&de=2')
    await act(async () => { await router.navigate(-1) })
    expect(screen.getByRole('heading', { name: 'Chọn đề IELTS' })).toBeInTheDocument()
    await act(async () => { await router.navigate(-1) })
    expect(screen.getByRole('heading', { name: 'Chọn dạng đề' })).toBeInTheDocument()
    await u.click(screen.getByRole('link', { name: /IELTS.*2 đề/ }))
    await u.click(screen.getByRole('link', { name: /^IELTS 2/ }))
    expect(start).not.toHaveBeenCalled()
    await begin(u)
    expect(await screen.findByRole('heading', { name: 'Reading Part 1' })).toBeInTheDocument()
    expect(start).toHaveBeenCalledWith({ testId: 2, fullName: 'Nguyễn An', phone: PHONE }, expect.any(Object))
  })

  test('dạng chưa có đề bị khóa', async () => {
    mockApi({ '/api/placement/tests': () => json(200, [ielts, { ...ielts, id: 2 }]) })
    renderAt(PATH)
    expect(await screen.findByRole('button', { name: /CEFR.*Chưa có đề/ })).toBeDisabled()
    expect(screen.getByRole('link', { name: /IELTS.*2 đề/ })).toBeInTheDocument()
  })

  test.each([
    ['?dang=khac&de=1', '', 'Chọn dạng đề'],
    ['?de=1', '', 'Chọn dạng đề'],
    ['?dang=ielts&de=999', '?dang=ielts', 'Chọn đề IELTS'],
    ['?dang=cefr&de=1', '?dang=cefr', 'Chọn đề CEFR'],
  ])('query không hợp lệ %s về bước trước', async (query, expected, heading) => {
    mockApi(list)
    const router = renderAt(PATH + query)
    expect(await screen.findByRole('heading', { name: heading })).toBeInTheDocument()
    expect(router.state.location.search).toBe(expected)
  })

  test.each(['mạng', 429, 503])('danh sách lỗi %s báo lỗi và thử lại được', async (failure) => {
    const u = userEvent.setup()
    let fail = true
    const fetchTests = vi.fn(() => {
      if (!fail) return list['/api/placement/tests']()
      if (failure === 'mạng') throw new TypeError('Failed to fetch')
      return err(Number(failure), 'busy')
    })
    mockApi({
      '/api/placement/tests': fetchTests,
    })
    renderAt(PATH)

    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(fetchTests).toHaveBeenCalledTimes(1)
    expect(screen.queryByRole('button', { name: 'Bắt đầu' })).not.toBeInTheDocument()
    fail = false
    await u.click(screen.getByRole('button', { name: 'Thử lại' }))
    expect(await screen.findByRole('heading', { name: 'Chọn dạng đề' })).toBeInTheDocument()
    expect(fetchTests).toHaveBeenCalledTimes(2)
  })

  test('danh sách chưa có đề thì hiện thông báo và ẩn nút bắt đầu', async () => {
    const calls = mockApi({ '/api/placement/tests': () => json(200, []) })
    renderAt(PATH)

    expect(await screen.findByRole('heading', { name: 'Chưa có đề kiểm tra' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Bắt đầu' })).not.toBeInTheDocument()
    expect(calls).not.toContain('/api/placement/attempts')
  })

  test('đề đã ngừng xuất bản: bước đầu vẫn hiện kết quả cũ', async () => {
    mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/me/placement': mineResponse(result), '/api/me/courses': () => json(200, []), '/api/placement/tests': () => json(200, []) })
    renderAt(PATH)
    expect(await screen.findByLabelText('Band tổng')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Chưa có đề kiểm tra' })).toBeInTheDocument()
  })

  test('đang có lượt dở thì không gọi xem trước (đề xuất bản có thể khác đề của lượt)', async () => {
    saveLocal(saved())
    const calls = mockApi(list)
    renderAt(`${PATH}?dang=cefr&de=3`)

    expect(await screen.findByRole('button', { name: 'Tiếp tục bài đang làm' })).toBeInTheDocument()
    expect(calls).not.toContain('/api/placement/tests')
    expect(screen.queryByText('30 câu')).not.toBeInTheDocument()
  })

  test('học viên đã đăng nhập: xem trước gửi kèm Bearer để không tính vào hạn mức IP của khách', async () => {
    const auths: (string | null)[] = []
    // Refresh chậm như mạng thật: mọi request bắt đầu trước khi có access token sẽ đi như khách.
    const slowRefresh = () => new Promise<Response>((r) => setTimeout(() => r(json(200, auth)), 50)) as unknown as Response
    mockApi({
      '/api/auth/refresh': slowRefresh,
      '/api/me/placement': mineResponse(),
      '/api/placement/tests': (_b, init) => {
        auths.push(new Headers(init?.headers).get('Authorization'))
        return list['/api/placement/tests']()
      },
    })
    renderAt(INTRO)

    expect(await screen.findByText('30 câu')).toBeInTheDocument()
    expect(auths.length).toBeGreaterThan(0)
    expect(auths.every((a) => a === 'Bearer t')).toBe(true)
  })

  test('thời gian không chẵn phút hiện theo giây', async () => {
    mockApi({ '/api/placement/tests': () => json(200, [{ ...ielts, questionCount: 1, timeLimitSec: 90, questionsBySkill: { LISTENING: 1 } }]) })
    renderAt(INTRO)

    expect(await screen.findByText('90 giây')).toBeInTheDocument()
    expect(screen.getByText('Nghe')).toBeInTheDocument()
  })

  const one = { '/api/placement/tests': () => json(200, [ielts]) }
  const guestResult = { ...result, recommendedCourse: null }
  const attempt = (r: PlacementResult) => () => json(200, { status: 'SUBMITTED', remainingSec: 0, result: r })

  test.each(['', '?dang=khac&de=1', '?dang=cefr&de=99'])('chỉ một đề: vào thẳng màn thông tin, không có Quay lại, giữ query "%s"', async (query) => {
    mockApi(one)
    const router = renderAt(PATH + query)
    expect(await screen.findByRole('heading', { name: ielts.title })).toBeInTheDocument()
    expect(screen.getByLabelText('Họ và tên')).toHaveAttribute('autocomplete', 'off')
    expect(screen.getByLabelText('Số điện thoại')).toHaveAttribute('type', 'tel')
    expect(screen.queryByRole('link', { name: 'Quay lại' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Điều khoản' })).toHaveAttribute('href', '/dieu-khoan')
    expect(screen.getByRole('link', { name: 'Điều khoản' })).toHaveAttribute('target', '_blank')
    expect(screen.queryByText(/đăng nhập để xem kết quả|gợi ý khóa/)).not.toBeInTheDocument()
    noAccountLinks()
    expect(router.state.location.search).toBe(query)
  })

  test('nhập sai: báo tại ô, không gọi API tạo lượt', async () => {
    const u = userEvent.setup()
    const calls = mockApi(one)
    renderAt(PATH)
    await u.type(await screen.findByLabelText('Họ và tên'), '  a  ')
    await u.type(screen.getByLabelText('Số điện thoại'), '0212345678')
    await u.click(screen.getByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByText('Họ tên cần 2–100 ký tự')).toBeInTheDocument()
    expect(screen.getByLabelText('Họ và tên')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('Số điện thoại')).toHaveAccessibleDescription('Số di động không hợp lệ')
    expect(calls).not.toContain('/api/placement/attempts')
  })

  test('chuẩn hóa họ tên và số +84 trước khi gửi; không lưu vào máy', async () => {
    const u = userEvent.setup()
    const start = vi.fn(() => json(201, started()))
    mockApi({ ...one, '/api/placement/attempts': start })
    renderAt(PATH)
    await u.type(await screen.findByLabelText('Họ và tên'), '  Nguyễn   Văn  An ')
    await u.type(screen.getByLabelText('Số điện thoại'), '+84 912.345-678')
    await u.keyboard('{Enter}')
    expect(await screen.findByRole('heading', { name: 'Reading Part 1' })).toBeInTheDocument()
    expect(start).toHaveBeenCalledWith({ testId: 1, fullName: 'Nguyễn Văn An', phone: '0912345678' }, expect.any(Object))
    expect(JSON.stringify(localStorage)).not.toMatch(/Nguyễn|912345678|912\.345/)
  })

  test('lỗi 400 của máy chủ vào đúng ô, dữ liệu đã nhập còn nguyên', async () => {
    const u = userEvent.setup()
    mockApi({ ...one, '/api/placement/attempts': () => err(400, 'validation_failed', { fullName: 'Tên chưa hợp lệ', phone: 'Số chưa hợp lệ' }) })
    renderAt(PATH)
    await begin(u)
    expect(await screen.findByText('Số chưa hợp lệ')).toBeInTheDocument()
    expect(screen.getByLabelText('Họ và tên')).toHaveAccessibleDescription('Tên chưa hợp lệ')
    expect(screen.getByLabelText('Số điện thoại')).toHaveValue(PHONE)
  })

  test('khách: nộp xong thấy band ngay, không khối khóa hay link đăng ký; tải lại cùng tab vẫn đọc được; Làm lại thì xóa', async () => {
    const u = userEvent.setup()
    let submitHeader: string | null = null
    const readTokens: (string | null)[] = []
    const calls = mockApi({
      ...one,
      '/api/placement/attempts': () => json(201, started()),
      '/api/placement/attempts/7/draft': () => json(200, { remainingSec: 880 }),
      '/api/placement/attempts/7/submit': (_b, init) => {
        submitHeader = new Headers(init?.headers).get('X-Placement-Token')
        return json(200, { submitted: true, result: guestResult })
      },
      '/api/placement/attempts/7': (_b, init) => {
        readTokens.push(new Headers(init?.headers).get('X-Placement-Token'))
        return attempt(guestResult)()
      },
    })
    renderAt(PATH)
    await begin(u)
    expect(await screen.findByRole('heading', { name: 'Reading Part 1' })).toBeInTheDocument()
    expect(loadLocal()).toMatchObject({ attemptId: 7, guestToken: 'tok', submitted: false })
    await answerAndSubmit(u)
    expect(await screen.findByLabelText('Band tổng')).toHaveTextContent('4.5')
    const card = screen.getByRole('region', { name: 'Kết quả kiểm tra đầu vào' })
    expect(within(card).queryByText(/khóa gợi ý/i)).not.toBeInTheDocument()
    expect(within(card).queryByRole('link')).not.toBeInTheDocument()
    noAccountLinks()
    expect(submitHeader).toBe('tok')
    expect(calls).not.toContain('/api/me/courses')
    expect(localStorage.length).toBe(0)
    expect(JSON.parse(sessionStorage.getItem('pps.placement.result')!)).toEqual({ attemptId: 7, guestToken: 'tok' })

    cleanup() // tải lại trang trong cùng tab
    renderAt(PATH)
    expect(await screen.findByLabelText('Band tổng')).toHaveTextContent('4.5')
    expect(readTokens).toEqual(['tok'])
    await u.click(await screen.findByRole('link', { name: 'Làm lại' }))
    expect(sessionStorage.length).toBe(0)
    expect(await screen.findByLabelText('Họ và tên')).toBeInTheDocument()
  })

  test('máy dùng chung: làm lại trong cùng tab không điền sẵn tên, số của người trước', async () => {
    const u = userEvent.setup()
    mockApi({
      ...one,
      '/api/placement/attempts': () => json(201, started()),
      '/api/placement/attempts/7/draft': () => json(200, { remainingSec: 880 }),
      '/api/placement/attempts/7/submit': () => json(200, { submitted: true, result: guestResult }),
    })
    renderAt(PATH)
    await begin(u)
    await answerAndSubmit(u)
    await u.click(await screen.findByRole('link', { name: 'Làm lại' }))
    expect(await screen.findByLabelText('Họ và tên')).toHaveValue('')
    expect(screen.getByLabelText('Số điện thoại')).toHaveValue('')
  })

  test('nhiều đề: dưới kết quả là "Chọn đề khác"', async () => {
    saveLocal({ attemptId: 7, guestToken: 'tok', submitted: true, answers: {}, deadlineMs: 0 })
    mockApi({ ...list, '/api/placement/attempts/7': attempt(guestResult) })
    renderAt(PATH)
    expect(await screen.findByRole('link', { name: 'Chọn đề khác' })).toBeInTheDocument()
  })

  test('bản lưu "đã nộp" của phiên bản trước: đọc kết quả bằng token rồi dọn máy', async () => {
    saveLocal({ attemptId: 7, guestToken: 'tok', submitted: true, answers: {}, deadlineMs: 0 })
    mockApi({ '/api/placement/attempts/7': attempt(guestResult) })
    renderAt(PATH)
    expect(await screen.findByLabelText('Band tổng')).toHaveTextContent('4.5')
    expect(screen.getByText('Band 5.0')).toBeInTheDocument()
    expect(screen.getByText('Đúng 2/3 câu')).toBeInTheDocument()
    expect(screen.queryByText(/đáp án/i)).not.toBeInTheDocument()
    expect(localStorage.length).toBe(0)
  })

  test.each([403, 404])('đọc lượt bị %i: dọn máy và báo lượt hết hiệu lực', async (status) => {
    saveLocal({ attemptId: 7, guestToken: 'tok', submitted: true, answers: {}, deadlineMs: 0 })
    mockApi({ ...one, '/api/placement/attempts/7': () => err(status, 'x') })
    renderAt(PATH)
    expect(await screen.findByText(/không còn hiệu lực/)).toBeInTheDocument()
    expect(localStorage.length).toBe(0)
  })

  test('đọc lượt lỗi mạng: giữ token, có nút Thử lại', async () => {
    const u = userEvent.setup()
    saveLocal({ attemptId: 7, guestToken: 'tok', submitted: true, answers: {}, deadlineMs: 0 })
    let down = true
    mockApi({ '/api/placement/attempts/7': () => { if (down) throw new TypeError('Failed to fetch'); return attempt(guestResult)() } })
    renderAt(PATH)
    expect(await screen.findByText(/Mất kết nối/)).toBeInTheDocument()
    expect(loadLocal()?.guestToken).toBe('tok')
    down = false
    await u.click(screen.getByRole('button', { name: 'Thử lại' }))
    expect(await screen.findByLabelText('Band tổng')).toHaveTextContent('4.5')
  })

  test('học viên: nộp báo attempt_already_submitted thì đọc kết quả của lượt', async () => {
    const u = userEvent.setup()
    mockApi({
      ...one,
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/placement': mineResponse(),
      '/api/me/courses': () => json(200, []),
      '/api/placement/attempts': () => json(201, started({ guestToken: undefined })),
      '/api/placement/attempts/7/submit': () => err(409, 'attempt_already_submitted'),
      '/api/placement/attempts/7': attempt(result),
    })
    renderAt(PATH)
    await begin(u)
    await answerAndSubmit(u)
    expect(await screen.findByLabelText('Band tổng')).toHaveTextContent('4.5')
    expect(screen.getByRole('link', { name: 'Mua gói học' })).toBeInTheDocument()
    expect(sessionStorage.length).toBe(0)
  })

  test('học viên chỉ một đề: chưa làm đề đó thì hiện kết quả gần nhất, họ tên điền sẵn', async () => {
    mockApi({ ...one, '/api/auth/refresh': () => json(200, auth), '/api/me/placement': mineResponse(latestOther), '/api/me/courses': () => json(200, []) })
    renderAt(PATH)
    expect(await screen.findByText(latestOther.testTitle)).toBeInTheDocument()
    expect(screen.getByLabelText('Họ và tên')).toHaveValue('Lan')
    expect(screen.getByRole('button', { name: 'Bắt đầu' })).toBeInTheDocument()
  })

  test('kết quả: khóa gợi ý đã ACTIVE thì "Vào học", TRIAL thì vẫn "Mua gói học"', async () => {
    const mine = (status: string) => ({ courseId: 3, slug: 'pre-ielts', title: 'Pre IELTS', targetType: 'IELTS', status, expiresAt: null, lastActivityAt: null })
    mockApi({ ...list, '/api/auth/refresh': () => json(200, auth), '/api/me/placement': mineResponse(result), '/api/me/courses': () => json(200, [mine('ACTIVE')]) })
    const first = renderAt(INTRO)
    expect(await screen.findByRole('link', { name: 'Vào học' })).toHaveAttribute('href', '/bai-giang/khoa/3')
    expect(screen.queryByRole('link', { name: 'Mua gói học' })).not.toBeInTheDocument()
    first.dispose()
    cleanup()
    mockApi({ ...list, '/api/auth/refresh': () => json(200, auth), '/api/me/placement': mineResponse(result), '/api/me/courses': () => json(200, [mine('TRIAL')]) })
    renderAt(INTRO)
    expect(await screen.findByRole('link', { name: 'Mua gói học' })).toBeInTheDocument()
  })

  test('chọn xem kết quả CEFR: hiện đúng đề, số câu đúng và %, không band hay khóa gợi ý', async () => {
    const u = userEvent.setup()
    const cefrResult: PlacementResult = {
      ...result, testId: cefr.id, testTitle: cefr.title, kind: 'CEFR', overallBand: null, recommendedCourse: null,
      skills: { READING: { correct: 2, total: 3, percent: 66.67, band: null, level: null }, GRAMMAR: { correct: 1, total: 3, percent: 33.33, band: null, level: null } },
    }
    mockApi({ ...list, '/api/auth/refresh': () => json(200, auth), '/api/me/placement': mineResponse(latestOther, cefrResult) })
    renderAt(`${PATH}?dang=cefr`)
    await u.click(await screen.findByRole('link', { name: /Đã làm · Xem kết quả/ }))
    const card = await screen.findByRole('region', { name: 'Kết quả kiểm tra đầu vào' })
    expect(within(card).getByText(cefr.title)).toBeInTheDocument()
    expect(within(card).getByText('Đúng 3/6 câu')).toBeInTheDocument()
    expect(within(card).getByText('Đúng 2/3 câu')).toBeInTheDocument()
    expect(within(card).getByText('67%')).toBeInTheDocument()
    expect(within(card).getByText('Đúng 1/3 câu')).toBeInTheDocument()
    expect(within(card).getByText('33%')).toBeInTheDocument()
    expect(within(card).getByText('Trình độ CEFR sẽ được bổ sung sau.')).toBeInTheDocument()
    expect(within(card).queryByText(/band/i)).not.toBeInTheDocument()
    expect(within(card).queryByText(/khóa gợi ý/i)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Làm lại' })).toBeInTheDocument()
  })

  test('kết quả CEFR đã quy đổi: hiện trình độ từng kỹ năng và khóa gợi ý', async () => {
    mockApi({ ...list, '/api/auth/refresh': () => json(200, auth), '/api/me/placement': mineResponse(cefrGraded), '/api/me/courses': () => json(200, []) })
    renderAt(`${PATH}?dang=cefr&de=3`)
    expect(await screen.findByLabelText('Trình độ CEFR')).toHaveTextContent('B1')
    expect(screen.getByText('B2')).toBeInTheDocument()
    expect(screen.getByText('A2')).toBeInTheDocument()
    expect(screen.getByText('Đúng 2/3 câu')).toBeInTheDocument()
    expect(screen.getByText('67%')).toBeInTheDocument()
    expect(screen.getByText('Phù hợp với trình độ B1 của bạn.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Mua gói học' })).toHaveAttribute('href', '/thanh-toan?khoa=pre-ielts')
    expect(screen.queryByLabelText('Band tổng')).not.toBeInTheDocument()
  })

  test('CEFR Dưới A1 và chưa có khóa gợi ý', async () => {
    mockApi({ ...list, '/api/auth/refresh': () => json(200, auth), '/api/me/placement': mineResponse({ ...cefrGraded, overallLevel: 'PRE_A1', recommendedCourse: null }), '/api/me/courses': () => json(200, []) })
    renderAt(PATH)
    expect(await screen.findByLabelText('Trình độ CEFR')).toHaveTextContent('Dưới A1')
    expect(screen.getByText('Chưa có khóa gợi ý cho trình độ Dưới A1. Hãy xem toàn bộ khóa học.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Xem các khóa' })).toHaveAttribute('href', '/khoa-hoc')
  })

  test('nộp đề CEFR nhận trình độ ngay', async () => {
    const u = userEvent.setup()
    mockApi({
      ...list,
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/placement': mineResponse(),
      '/api/placement/attempts': () => json(201, started({ guestToken: undefined })),
      '/api/placement/attempts/7/submit': () => json(200, { submitted: true, result: cefrGraded }),
    })
    renderAt(`${PATH}?dang=cefr&de=3`)
    await begin(u)
    await answerAndSubmit(u)
    expect(await screen.findByLabelText('Trình độ CEFR')).toHaveTextContent('B1')
  })

  test('học viên: có kết quả cũ thì hiện kèm nút làm lại; nộp xong nhận kết quả ngay', async () => {
    const u = userEvent.setup()
    mockApi({
      ...list,
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/placement': mineResponse(oldResult),
      '/api/placement/attempts': () => json(201, started({ guestToken: undefined })),
      '/api/placement/attempts/7/submit': () => json(200, { submitted: true, result }),
    })
    renderAt(INTRO)
    expect(await screen.findByLabelText('Band tổng')).toHaveTextContent('3.0')
    await begin(u, 'Làm lại')
    await answerAndSubmit(u)
    await waitFor(() => expect(screen.getByLabelText('Band tổng')).toHaveTextContent('4.5'))
    expect(localStorage.length).toBe(0)
  })

  test('học viên hết lượt (409 lúc bắt đầu) thì hiện kết quả đúng đề dù có đề khác mới hơn', async () => {
    const u = userEvent.setup()
    mockApi({
      ...list,
      '/api/auth/refresh': () => json(200, auth),
      '/api/me/placement': mineResponse(latestOther, result),
      '/api/placement/attempts': () => err(409, 'placement_retakes_exhausted', { testId: 1 }),
    })
    renderAt(INTRO)
    await begin(u, 'Làm lại')
    expect(await screen.findByText(/hết lượt làm lại/)).toBeInTheDocument()
    expect(screen.getByLabelText('Band tổng')).toHaveTextContent('4.5')
    expect(screen.getByText(ielts.title)).toBeInTheDocument()
    expect(screen.queryByText(latestOther.testTitle)).not.toBeInTheDocument()
  })

  test('lỗi bắt đầu: 404 placement_unavailable hiện Chưa có đề kiểm tra', async () => {
    const u = userEvent.setup()
    let published = true
    mockApi({
      '/api/placement/tests': () => json(200, published ? [ielts] : []),
      '/api/placement/attempts': () => { published = false; return err(404, 'placement_unavailable') },
    })
    renderAt(INTRO)
    await begin(u)
    expect(await screen.findByRole('heading', { name: 'Chưa có đề kiểm tra' })).toBeInTheDocument()
  })

  test('429 nhắc thử lại sau, mạng đứt báo kết nối', async () => {
    const u = userEvent.setup()
    let n = 0
    vi.stubGlobal('fetch', async (url: string) => {
      if (url === '/api/auth/refresh') return err(401, 'no')
      if (url === '/api/placement/tests') return list['/api/placement/tests']()
      if (n++ === 0) return err(429, 'rate_limited')
      throw new TypeError('Failed to fetch')
    })
    renderAt(INTRO)
    await begin(u)
    expect(await screen.findByText(/thử lại sau/)).toBeInTheDocument()
    await u.click(screen.getByRole('button', { name: 'Bắt đầu' })) // dữ liệu đã nhập không mất
    expect(await screen.findByText(/Mất kết nối/)).toBeInTheDocument()
  })

  test('tải lại trang: khách tiếp tục lượt từ localStorage, không gọi POST mới', async () => {
    const u = userEvent.setup()
    saveLocal(saved({ answers: { 11: { choiceId: 2 } } }))
    const calls = mockApi({})
    renderAt('/kiem-tra-dau-vao')
    await u.click(await screen.findByRole('button', { name: 'Tiếp tục bài đang làm' }))
    expect(await screen.findByRole('radio', { name: /Beta/ })).toHaveAttribute('aria-checked', 'true')
    expect(calls).not.toContain('/api/placement/attempts')
  })

  test('phần Nghe: phát thẳng link audio của nhóm, không xin lượt nghe; câu không thuộc nhóm thì không có audio', async () => {
    const u = userEvent.setup()
    const play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
    vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(() => {})
    const group = { id: 5, title: 'Section 1', instruction: 'Nghe rồi chọn đáp án.', passageHtml: null, sortOrder: 1, hasAudio: true, audioDurationMs: 61_000, audioUrl: 'http://audio.test/a.mp3' }
    const heard = { ...question, id: 10, skill: 'LISTENING', groupId: 5 }
    const calls = mockApi({ ...list, '/api/placement/attempts': () => json(200, started({ questions: [heard, question], groups: [group] })) })
    renderAt(INTRO)
    await begin(u)
    const audio = await screen.findByRole('region', { name: 'Audio' })
    expect(screen.getByText('Nghe rồi chọn đáp án.')).toBeInTheDocument()
    await u.click(within(audio).getByRole('button', { name: 'Phát' }))
    await waitFor(() => expect(play).toHaveBeenCalled())
    expect((play.mock.contexts[0] as HTMLAudioElement).src).toBe('http://audio.test/a.mp3')
    expect(calls.filter((c) => c.includes('play'))).toEqual([])
    await u.click(screen.getByRole('button', { name: 'Reading 1' }))
    await u.click(screen.getByRole('button', { name: 'Bắt đầu Reading' }))
    expect(screen.getByRole('heading', { name: 'Reading Part 1' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Audio' })).not.toBeInTheDocument()
    vi.restoreAllMocks()
  })

  test('phím tắt: chọn đáp án, đổi câu đang làm, phát audio; phím bị khóa khi hộp mở', async () => {
    const u = userEvent.setup()
    const play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
    vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(() => {})
    const group = { id: 5, title: 'Section 1', instruction: null, passageHtml: null, sortOrder: 1, hasAudio: true, audioDurationMs: 61_000, audioUrl: 'http://audio.test/a.mp3' }
    mockApi({ ...list, '/api/placement/attempts': () => json(200, started({ questions: [{ ...question, id: 10, groupId: 5 }, { ...question, groupId: 5 }], groups: [group] })) })
    renderAt(INTRO)
    await begin(u)
    const first = within(await screen.findByRole('article', { name: 'Câu 1' }))
    const second = within(screen.getByRole('article', { name: 'Câu 2' }))
    await u.keyboard('b')
    expect(first.getByRole('radio', { name: /Beta/ })).toHaveAttribute('aria-checked', 'true')
    await u.keyboard('1')
    expect(first.getByRole('radio', { name: /Alpha/ })).toHaveAttribute('aria-checked', 'true')
    await u.keyboard(' ')
    await waitFor(() => expect(play).toHaveBeenCalled())
    await u.keyboard('{ArrowRight}b')
    expect(second.getByRole('radio', { name: /Beta/ })).toHaveAttribute('aria-checked', 'true')
    expect(first.getByRole('radio', { name: /Alpha/ })).toHaveAttribute('aria-checked', 'true')
    await u.keyboard('{ArrowLeft}')
    expect(screen.getByRole('button', { name: /^Câu 1/ })).toHaveAttribute('aria-current', 'step')
    await u.click(screen.getByRole('button', { name: 'Xem lại và nộp' }))
    expect(screen.getByRole('alertdialog')).toBeInTheDocument()
    await u.keyboard('{ArrowRight}')
    expect(screen.getByRole('button', { name: /^Câu 1, đã/ })).toHaveAttribute('aria-current', 'step')
    await u.keyboard('{Escape}')
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    vi.restoreAllMocks()
  })

  test('nộp khi mất mạng: chờ có mạng rồi gửi, kèm thông báo', async () => {
    const u = userEvent.setup()
    saveLocal(saved())
    let online = false
    const submit = vi.fn()
    vi.stubGlobal('fetch', async (url: string) => {
      if (url === '/api/auth/refresh') return err(401, 'no')
      if (url.endsWith('/draft')) return json(200, { remainingSec: 800 })
      if (!url.endsWith('/submit')) return json(404)
      if (!online) throw new TypeError('Failed to fetch')
      submit()
      return json(200, { submitted: true, result: { ...result, recommendedCourse: null } })
    })
    renderAt('/kiem-tra-dau-vao')
    await u.click(await screen.findByRole('button', { name: 'Tiếp tục bài đang làm' }))
    await u.click(await screen.findByRole('radio', { name: /Alpha/ }))
    await u.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await u.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
    expect((await screen.findAllByText(/sẽ được nộp ngay khi có mạng/)).length).toBeGreaterThan(0)
    online = true
    await act(async () => { window.dispatchEvent(new Event('online')) })
    expect(await screen.findByLabelText('Band tổng')).toBeInTheDocument()
    expect(submit).toHaveBeenCalledTimes(1)
  })
})
