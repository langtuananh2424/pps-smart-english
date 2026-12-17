import { QueryClientProvider } from '@tanstack/react-query'
import { act, render, renderHook, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { setAccessToken } from '../../lib/api'
import { makeQueryClient } from '../../lib/queryClient'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'
import { describeAnswer } from './describe'
import { canCheckAnswer, isAnswered, rendererOf } from './questions/registry'
import { ResultView, formatScore } from './ResultView'
import type { Answer, AttemptResult, Bank, Question } from './types'
import { formatClock, useCountdown } from './useCountdown'

const q = (type: string, payload: unknown, extra: Partial<Question> = {}): Question => ({ id: 1, type, prompt: 'P', payload, ...extra })
const matchQuestion = q('MATCH', {
  items: [{ id: 'a', text: 'Rain' }, { id: 'b', text: 'Wind' }, { id: 'c', text: 'Sun' }],
  options: [{ id: 'x', text: 'so' }, { id: 'y', text: 'but' }, { id: 'z', text: 'and' }],
})

// Dựng một renderer, trả mảng các giá trị onChange đã phát ra.
const elements = [
  { code: 'INVERSION', name: 'Inversion', colorHex: '#6d28d9' },
  { code: 'RELATIVE_CLAUSE', name: 'Relative clause', colorHex: '#255a78' },
  { code: 'PASSIVE', name: 'Passive voice', colorHex: null },
]
const withClient = (ui: React.ReactElement) => <MemoryRouter><QueryClientProvider client={makeQueryClient()}>{ui}</QueryClientProvider></MemoryRouter>

function mount(question: Question, initial?: Answer, disabled = false) {
  mockApi({ '/api/grammar-elements': () => json(200, elements) })
  const out: (Answer | undefined)[] = []
  const { Component } = rendererOf(question.type)
  let value = initial
  const ui = () => <Component question={question} value={value} disabled={disabled} onChange={(v) => { value = v; out.push(v); view.rerender(withClient(ui())) }} />
  const view = render(withClient(ui()))
  return out
}

const linesQuestion = q('MATCH', {
  display: 'LINES',
  items: [{ id: 'a', text: 'Rain' }, { id: 'b', text: 'Wind' }, { id: 3, text: 'Sun' }],
  options: [{ id: 'x', text: 'so' }, { id: 'y', text: 'but' }, { id: 6, text: 'and' }],
})

describe('renderer tạo đúng answer', () => {
  test('CHOICE_ONE', async () => {
    const out = mount(q('CHOICE_ONE', {}, { choices: [{ id: 5, label: 'A', content: 'However' }, { id: 6, label: 'B', content: 'Because' }] }))
    await userEvent.click(screen.getByRole('radio', { name: /Because/ }))
    expect(out.at(-1)).toEqual({ choiceId: 6 })
  })
  test('MATCH Cách A: chọn, đổi, bỏ; không cho dùng lặp lựa chọn trừ khi reuse', async () => {
    const out = mount(matchQuestion)
    const user = userEvent.setup()
    const radio = (item: string, option: string) => within(screen.getByRole('radiogroup', { name: new RegExp(item) })).getByRole('radio', { name: new RegExp(option) })
    expect(isAnswered('MATCH', undefined)).toBe(false)
    expect(canCheckAnswer(matchQuestion, undefined)).toBe(false)
    await user.click(radio('Rain', 'so'))
    expect(out.at(-1)).toEqual({ matches: { a: 'x' } })
    await user.click(radio('Wind', 'so'))
    expect(out.at(-1)).toEqual({ matches: { b: 'x' } })
    await user.click(radio('Wind', 'so'))
    expect(out.at(-1)).toBeUndefined()
    expect(isAnswered('MATCH', { matches: { a: 'x' } })).toBe(true)
  })
  test('MATCH Cách A: reuse cho một lựa chọn trả lời nhiều mục', async () => {
    const out = mount(q('MATCH', { ...(matchQuestion.payload as object), reuse: true }))
    const user = userEvent.setup()
    await user.click(within(screen.getByRole('radiogroup', { name: /Rain/ })).getByRole('radio', { name: /so/ }))
    await user.click(within(screen.getByRole('radiogroup', { name: /Wind/ })).getByRole('radio', { name: /so/ }))
    expect(out.at(-1)).toEqual({ matches: { a: 'x', b: 'x' } })
  })
  test('MATCH Cách A: câu đã lưu bị khóa thì không bấm được', async () => {
    const out = mount(matchQuestion, { matches: { a: 'x' } }, true)
    for (const option of screen.getAllByRole('radio')) expect(option).toBeDisabled()
    await userEvent.click(screen.getAllByRole('radio')[0])
    expect(out).toHaveLength(0)
  })
  test('MATCH LINES: nối và bỏ cặp bằng bàn phím, câu trả lời dở vẫn được ghi nhận', async () => {
    const out = mount(linesQuestion)
    const user = userEvent.setup()
    const rain = screen.getByRole('button', { name: 'Rain' })
    const so = screen.getByRole('button', { name: 'so' })
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument()
    expect(screen.queryByText(/^Cột(?:\s|$)/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/0\/3/)).not.toBeInTheDocument()
    expect(canCheckAnswer(linesQuestion, undefined)).toBe(false)

    await user.tab()
    expect(rain).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(rain).toHaveAttribute('aria-pressed', 'true')
    await user.tab()
    await user.tab()
    await user.tab()
    expect(so).toHaveFocus()
    await user.keyboard(' ')
    expect(out.at(-1)).toEqual({ matches: { a: 'x' } })
    expect(rain).toHaveAccessibleDescription('Đã nối với so')
    expect(so).toHaveAccessibleDescription('Đã nối với Rain')
    expect(isAnswered('MATCH', out.at(-1))).toBe(true)
    expect(canCheckAnswer(linesQuestion, out.at(-1))).toBe(false)

    await user.keyboard('{Enter}')
    await user.tab({ shift: true })
    await user.tab({ shift: true })
    await user.tab({ shift: true })
    expect(rain).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(out.at(-1)).toBeUndefined()
    expect(screen.getByRole('status')).toHaveTextContent('Đã bỏ nối')
  })
  test('MATCH LINES: nối đè cặp cũ thì tự bỏ đường nối cũ, chỉ cho kiểm tra sau khi nối đủ', async () => {
    const out = mount(linesQuestion, { matches: { a: 'x' } })
    const user = userEvent.setup()
    const click = async (name: string) => user.click(screen.getByRole('button', { name }))

    await click('Wind')
    await click('so')
    expect(out.at(-1)).toEqual({ matches: { b: 'x' } })
    expect(screen.getByRole('status')).toHaveTextContent('Đã nối “Wind” với “so”')
    expect(screen.getByRole('button', { name: 'so' })).toHaveAccessibleDescription('Đã nối với Wind')
    await click('Rain')
    await click('but')
    expect(out.at(-1)).toEqual({ matches: { b: 'x', a: 'y' } })
    expect(canCheckAnswer(linesQuestion, out.at(-1))).toBe(false)
    await click('and')
    await click('Sun')
    expect(out.at(-1)).toEqual({ matches: { b: 'x', a: 'y', 3: 6 } })
    expect(canCheckAnswer(linesQuestion, out.at(-1))).toBe(true)
    expect(screen.queryByText('Đã nối 3/3 cặp')).not.toBeInTheDocument()
    expect(canCheckAnswer(linesQuestion, { matches: { a: 'x', b: 'x', 3: 6 } })).toBe(false)
  })
  test('MATCH LINES: hiển thị các cặp đã lưu khi khóa câu trả lời', async () => {
    const out = mount(linesQuestion, { matches: { a: 'x', 3: 6 } }, true)
    const rain = screen.getByRole('button', { name: 'Rain' })
    const and = screen.getByRole('button', { name: 'and' })
    expect(rain).toHaveAccessibleDescription('Đã nối với so')
    expect(and).toHaveAccessibleDescription('Đã nối với Sun')
    for (const option of screen.getAllByRole('button')) expect(option).toBeDisabled()
    await userEvent.click(rain)
    await userEvent.click(and)
    expect(out).toHaveLength(0)
  })
  test('GAP_FILL điền từ nối vào đoạn văn', async () => {
    const out = mount(q('GAP_FILL', { text: 'It rained {1} we stayed.', gaps: [{ id: '1', mode: 'TYPE' }] }))
    await userEvent.type(screen.getByLabelText('Chỗ trống 1'), 'so')
    expect(out.at(-1)).toEqual({ gaps: { 1: 'so' } })
  })
  test('GAP_FILL dùng label làm tên ô, thiếu thì "Chỗ trống id"', () => {
    mount(q('GAP_FILL', { text: 'A {1} b {2}.', gaps: [{ id: '1', mode: 'TYPE', label: 'Từ nối chỉ nguyên nhân' }, { id: '2', mode: 'TYPE' }] }))
    expect(screen.getByLabelText('Từ nối chỉ nguyên nhân')).toBeInTheDocument()
    expect(screen.getByLabelText('Chỗ trống 2')).toBeInTheDocument()
  })
  test('REWRITE', async () => {
    const out = mount(q('REWRITE', { sentence: 'S', requiredWord: 'although', requiredElement: 'PASSIVE' }))
    await userEvent.type(screen.getByLabelText('Câu trả lời của bạn'), 'Hi')
    expect(out.at(-1)).toEqual({ text: 'Hi' })
  })
  test('PICK_IN_TEXT: chọn cụm rồi gắn nhãn, index từ 0 và end tính cả', async () => {
    const out = mount(q('PICK_IN_TEXT', { tokens: ['The', 'book', 'was', 'read'], spanCount: 1 }))
    await userEvent.click(screen.getByRole('button', { name: 'was' }))
    await userEvent.click(screen.getByRole('button', { name: 'read' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Passive voice' }))
    expect(out.at(-1)).toEqual({ spans: [{ start: 2, end: 3, element: 'PASSIVE' }] })
  })
  test('FIX_ERROR', async () => {
    const out = mount(q('FIX_ERROR', { tokens: ['He', 'go', 'home'] }))
    await userEvent.click(screen.getByRole('radio', { name: /go/ }))
    expect(isAnswered('FIX_ERROR', out.at(-1))).toBe(false) // mới chọn từ, chưa nhập bản sửa
    await userEvent.type(screen.getByRole('textbox'), 'goes')
    expect(out.at(-1)).toEqual({ position: 1, correction: 'goes' })
    expect(isAnswered('FIX_ERROR', out.at(-1))).toBe(true)
  })
  test('ORDER xếp từ: thêm và bỏ khối', async () => {
    const out = mount(q('ORDER', { join: 'SPACE', units: [{ id: 'b1', text: 'I' }, { id: 'b2', text: 'run' }] }))
    await userEvent.click(screen.getByRole('button', { name: 'run' }))
    await userEvent.click(screen.getByRole('button', { name: 'I' }))
    expect(out.at(-1)).toEqual({ order: ['b2', 'b1'] })
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ khối run' }))
    expect(out.at(-1)).toEqual({ order: ['b1'] })
  })
  test('WRITING không có đáp án và không tính câu chưa làm', () => {
    mount(q('WRITING', {}, { id: 42 }))
    expect(screen.getByText('Dạng câu này chưa hỗ trợ ở màn này')).toBeInTheDocument()
    expect(isAnswered('WRITING', { text: 'x' })).toBe(false)
  })
  test('SPEAKING cũng chỉ báo trung tính', () => {
    mount(q('SPEAKING', {}, { id: 43 }))
    expect(screen.queryByRole('link')).toBeNull()
  })
})

describe('mô tả đáp án ở màn kết quả', () => {
  test('điền chỗ trống đáp án đúng nhiều lựa chọn, spot-fix, identify', () => {
    const gaps = q('GAP_FILL', { text: '{1} {2}', gaps: [{ id: '1', mode: 'TYPE' }, { id: '2', mode: 'TYPE' }] })
    expect(describeAnswer(gaps, { gaps: { 1: { accepted: ['so', 'thus'] }, 2: { accepted: ['and'] } } })).toBe('1: so / thus; 2: and')
    expect(describeAnswer(q('FIX_ERROR', { tokens: ['He', 'go'] }), { position: 1, corrections: ['goes'] })).toBe('go → goes')
    expect(describeAnswer(q('PICK_IN_TEXT', { tokens: ['a', 'b'] }), { spans: [{ start: 0, end: 1, element: 'PASSIVE' }] }, () => 'Passive voice')).toBe('a b (Passive voice)')
  })
})

describe('đồng hồ', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => vi.useRealTimers())

  test('đếm ngược và gọi hết giờ đúng một lần', () => {
    const onExpire = vi.fn()
    const { result } = renderHook(() => useCountdown(3, false, 1, onExpire))
    expect(result.current).toBe(3)
    act(() => vi.advanceTimersByTime(2000))
    expect(result.current).toBe(1)
    act(() => vi.advanceTimersByTime(5000))
    expect(result.current).toBe(0)
    expect(onExpire).toHaveBeenCalledTimes(1)
  })
  test('tạm dừng thì đứng yên; đồng bộ lại thì lấy số của server', () => {
    const onExpire = vi.fn()
    const { result, rerender } = renderHook(({ s, p, k }) => useCountdown(s, p, k, onExpire), { initialProps: { s: 10, p: false, k: 1 } })
    act(() => vi.advanceTimersByTime(3000))
    rerender({ s: 7, p: true, k: 2 })
    act(() => vi.advanceTimersByTime(60_000))
    expect(result.current).toBe(7)
    expect(onExpire).not.toHaveBeenCalled()
    rerender({ s: 20, p: false, k: 3 })
    expect(result.current).toBe(20)
  })
  test('định dạng mm:ss', () => expect(formatClock(605)).toBe('10:05'))
})

const bank: Bank = {
  id: 7, title: 'Bộ 1', lessonId: 1, isTrial: false, mode: 'PRACTICE', timeLimitSec: null,
  questions: [
    q('CHOICE_ONE', {}, { id: 1, instruction: 'Chọn từ nối thích hợp.', prompt: 'Chọn', choices: [{ id: 5, label: 'A', content: 'So' }] }),
    q('REWRITE', { sentence: 's', requiredElement: 'PASSIVE' }, { id: 2, prompt: 'Viết lại' }),
    q('WRITING', {}, { id: 3, prompt: 'Viết bài' }),
  ],
}
const result = (extra: Partial<AttemptResult> = {}): AttemptResult => ({
  id: 9, bankId: 7, score: 1.5, maxScore: 2,
  results: [
    { questionId: 1, isCorrect: true, correctAnswer: { choiceId: 5 }, explanation: 'Vì so' },
    { questionId: 2, isCorrect: null },
  ],
  pendingJobs: [], ...extra,
})

describe('màn kết quả', () => {
  const view = (r: AttemptResult) => {
    mockApi({ '/api/grammar-elements': () => json(200, elements) })
    return render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter>
          <ResultView bank={bank} initial={r} answers={{ 1: { choiceId: 5 } }} onRetry={() => {}} />
        </MemoryRouter>
      </QueryClientProvider>,
    )
  }
  test('điểm giữ số lẻ, đúng/sai, bài làm, đáp án, giải thích; Viết không tính', () => {
    expect(formatScore(1.456)).toBe('1.46')
    expect(formatScore(2)).toBe('2')
    view(result())
    expect(screen.getByLabelText('Điểm')).toHaveTextContent('1.5/2')
    expect(screen.getAllByText('Đúng').length).toBeGreaterThan(0)
    expect(screen.getByText('Vì so')).toBeInTheDocument()
    expect(screen.getAllByText('A. So')).toHaveLength(2)
    expect(screen.getByLabelText('Kết quả từng câu')).toBeInTheDocument()
  })
  test('không có bài làm trong phiên thì ẩn dòng Bài làm', () => {
    mockApi({ '/api/grammar-elements': () => json(200, elements) })
    render(
      <QueryClientProvider client={makeQueryClient()}>
        <MemoryRouter>
          <ResultView bank={bank} initial={result()} onRetry={() => {}} />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    expect(screen.queryByText('Bài làm:')).not.toBeInTheDocument()
    expect(screen.getByText('Đáp án đúng:')).toBeInTheDocument()
  })
  test('đang chấm AI và hết lượt AI', () => {
    view(result({ pendingJobs: [3], aiQuotaRequired: true, products: [{ id: 1, name: 'Gói 10 lượt' }] }))
    // D-145 hướng b: còn câu AI đang chấm thì chưa hiện điểm hay kết quả từng câu
    expect(screen.getByRole('status')).toHaveTextContent('đang chấm')
    expect(screen.queryByText('1.5')).not.toBeInTheDocument()
    expect(screen.queryByText('Đúng')).not.toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('Gói 10 lượt')
  })
  test('chưa có passed (còn câu AI chưa chấm) thì không hiện Đạt hay Chưa đạt', () => {
    view(result({ aiQuotaRequired: true, passPct: 70, products: [{ id: 1, name: 'Gói 10 lượt' }] }))
    expect(screen.queryByText(/Chưa đạt/)).not.toBeInTheDocument()
    expect(screen.queryByText(/Đạt yêu cầu/)).not.toBeInTheDocument()
  })
})

describe('trang làm bài', () => {
  beforeEach(() => setAccessToken('t'))
  const wire = (over: Record<string, (b: unknown) => Response> = {}) =>
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/grammar-elements': () => json(200, elements),
      '/api/banks/7': () => json(200, bank),
      '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [] }),
      '/api/banks/7/attempts': () => json(201, { id: 9, bankId: 7, startedAt: 'x', timeLimitSec: null }),
      '/api/attempts/9/progress': () => json(200, { attemptId: 9, paused: false }),
      '/api/attempts/9/submit': () => json(200, result()),
      ...over,
    })

  test('chỉ tạo lượt khi bấm Bắt đầu, làm rồi nộp ra kết quả', async () => {
    const calls = wire()
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await userEvent.click(await screen.findByRole('radio', { name: /So/ }))
    expect(screen.getByText(/Chọn từ nối thích hợp\./)).toBeInTheDocument() // instruction thay tên dạng
    await userEvent.click(screen.getByRole('button', { name: 'Câu 3' }))
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    expect(screen.getByText(/Còn 2 câu chưa làm/)).toBeInTheDocument() // câu 2 chưa làm + câu Viết chưa mở phiên (sẽ tính 0 điểm)
    await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
    expect(await screen.findByLabelText('Điểm')).toHaveTextContent('1.5/2')
    expect(calls.filter((c) => c === '/api/banks/7/attempts')).toHaveLength(1)
  })

  test('có lượt dở thì vào làm tiếp, nạp nháp, không tạo lượt mới', async () => {
    const calls = wire({
      '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [{ id: 9, bankId: 7, startedAt: 'x' }] }),
      '/api/attempts/9/progress': () => json(200, { attemptId: 9, paused: false, answers: [{ questionId: 1, answer: { choiceId: 5 } }] }),
    })
    renderAt('/bai-tap/7')
    expect(await screen.findByRole('radio', { name: /So/ })).toHaveAttribute('aria-checked', 'true')
    expect(calls).not.toContain('/api/banks/7/attempts')
  })

  test('chuyển câu bằng bàn phím giữ focus và nháp của các câu đã làm', async () => {
    const drafts: unknown[] = []
    wire({
      '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [{ id: 9, bankId: 7, startedAt: 'x' }] }),
      '/api/attempts/9/draft': (body) => {
        drafts.push(body)
        return json(200, { attemptId: 9, paused: false })
      },
    })
    renderAt('/bai-tap/7')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('radio', { name: /So/ }))
    const nav = within(screen.getByRole('navigation', { name: 'Điều hướng câu hỏi' }))
    const second = nav.getByRole('button', { name: 'Câu 2' })
    second.focus()
    await user.keyboard('{Enter}')
    expect(second).toHaveFocus()
    expect(second).toHaveAttribute('aria-current', 'step')
    await user.type(screen.getByRole('textbox', { name: 'Câu trả lời của bạn' }), 'Bản nháp')
    const first = nav.getByRole('button', { name: 'Câu 1, đã làm' })
    first.focus()
    await user.keyboard('{Enter}')
    expect(first).toHaveFocus()
    expect(screen.getByRole('radio', { name: /So/ })).toHaveAttribute('aria-checked', 'true')

    await act(async () => { window.dispatchEvent(new Event('online')) })
    expect(drafts.at(-1)).toEqual({
      answers: [{ questionId: 1, answer: { choiceId: 5 } }, { questionId: 2, answer: { text: 'Bản nháp' } }],
    })
  })

  test('D-146: tải lại bộ bài sau khi bắt đầu lượt và sau khi Làm lại', async () => {
    const calls = wire({ '/api/attempts/9/submit': () => json(200, result()) })
    renderAt('/bai-tap/7')
    const banks = () => calls.filter((c) => c === '/api/banks/7').length
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await screen.findByRole('radio', { name: /So/ })
    expect(banks()).toBe(2) // lần đầu (seed 0) + sau khi lượt mở
    await userEvent.click(screen.getByRole('button', { name: 'Câu 3' }))
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
    await userEvent.click(await screen.findByRole('button', { name: /Làm lại/ }))
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await screen.findByRole('radio', { name: /So/ })
    expect(banks()).toBe(3)
  })

  test.each([
    ['bank_locked', 403, 'Bộ bài tập đang khóa'],
    ['bank_not_found', 404, 'Không tìm thấy bộ bài tập'],
  ])('lỗi %s', async (code, status, title) => {
    wire({ '/api/banks/7': () => json(status, { error: { code, message: 'x' } }) })
    renderAt('/bai-tap/7')
    expect(await screen.findByRole('heading', { name: title })).toBeInTheDocument()
  })

  test('bài thi chưa đạt tiến độ nêu cần bao nhiêu phần trăm', async () => {
    wire({ '/api/banks/7': () => json(403, { error: { code: 'exam_locked', message: 'x', details: { progressPercent: 39, requiredPercent: 80 } } }) })
    renderAt('/bai-tap/7')
    expect(await screen.findByText(/≥ 80% .* hiện 39%/)).toBeInTheDocument()
  })

  test('nộp lỗi 503 thì báo và cho nộp lại', async () => {
    wire({ '/api/attempts/9/submit': () => apiError(503, 'bận') })
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Câu 3' }))
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    const dialog = await screen.findByRole('alertdialog')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Nộp bài' }))
    await waitFor(() => expect(screen.getByRole('alertdialog')).toHaveTextContent('Hệ thống đang bận'))
    expect(within(dialog).getByRole('button', { name: 'Nộp bài' })).not.toBeDisabled()
  })

  test.each([
    ['/bai-tap/7?khoa=3', '/bai-tap/khoa/3/kiem-tra/9/ket-qua'],
    ['/bai-tap/7', '/bai-tap/7'],
  ])('nộp xong từ %s đi tới %s', async (from, to) => {
    wire()
    const router = renderAt(from)
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Câu 3' }))
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
    await waitFor(() => expect(router.state.location.pathname).toBe(to))
    if (to === from) expect(await screen.findByLabelText('Điểm')).toBeInTheDocument()
  })

  test('có ?khoa nhưng là Luyện ép thì vẫn hiện kết quả Luyện ép', async () => {
    wire({ '/api/attempts/9/submit': () => json(200, { id: 9, bankId: 7, forced: { correctCount: 1, totalCount: 2, percent: 50, passed: false, parts: [], attemptNo: 1, hintEveryN: 3 } }) })
    const router = renderAt('/bai-tap/7?khoa=3')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Câu 3' }))
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
    expect(await screen.findByText('Chưa đạt yêu cầu')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/bai-tap/7')
  })

  test('Luyện ép: nhấn vào phần để làm lại gửi partIds, mở luôn lượt mới; lỗi hiện tại màn kết quả', async () => {
    const parts = [
      { groupId: 4, title: 'Part 1', correct: 1, total: 2, passPct: 70, passed: false, inAttempt: true },
      { groupId: 5, title: 'Part 2', correct: 2, total: 2, passPct: 70, passed: true, inAttempt: true },
    ]
    const forced = { id: 9, bankId: 7, forced: { correctCount: 3, totalCount: 4, percent: 75, passed: false, parts, attemptNo: 1, hintEveryN: 3 } }
    const bodies: unknown[] = []
    let fail = true
    const calls = wire({
      '/api/attempts/9/submit': () => json(200, forced),
      '/api/banks/7/attempts': (body) => {
        if (body && (body as { partIds?: number[] }).partIds) {
          bodies.push(body)
          return fail ? apiError(409, 'Chưa làm lần nào') : json(201, { id: 10, bankId: 7, startedAt: 'x', timeLimitSec: null })
        }
        return json(201, { id: 9, bankId: 7, startedAt: 'x', timeLimitSec: null })
      },
      '/api/attempts/10/progress': () => json(200, { attemptId: 10, paused: false }),
    })
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Câu 3' }))
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
    await userEvent.click(await screen.findByRole('button', { name: /Part 1/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Chưa làm lần nào')
    expect(bodies).toEqual([{ partIds: [4] }])
    fail = false
    await userEvent.click(screen.getByRole('button', { name: /Part 1/ }))
    expect(await screen.findByRole('radio', { name: /So/ })).toBeInTheDocument() // vào thẳng lượt mới, không qua Intro
    expect(screen.queryByRole('button', { name: 'Bắt đầu' })).toBeNull()
    expect(calls.filter((c) => c === '/api/banks/7/attempts')).toHaveLength(3)
  })

  test.each([
    ['/bai-tap/khoa/3/luyen-tap/grammar', '/bai-tap/khoa/3/luyen-tap/grammar'],
    [undefined, '/bai-tap'],
    ['//evil.com', '/bai-tap'],
    ['https://x', '/bai-tap'],
  ])('nút quay lại với from=%s về %s ở màn giới thiệu, đang làm và kết quả', async (from, to) => {
    wire()
    const router = renderAt('/bai-tap')
    await act(() => router.navigate('/bai-tap/7', { state: from ? { from } : undefined }))
    const back = () => screen.getByRole('link', { name: /^(Quay lại|Về danh sách)/ })
    expect(await screen.findByRole('button', { name: 'Bắt đầu' })).toBeInTheDocument()
    expect(back()).toHaveAttribute('href', to)
    await userEvent.click(screen.getByRole('button', { name: 'Bắt đầu' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Câu 3' }))
    expect(back()).toHaveAttribute('href', to)
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
    expect(await screen.findByLabelText('Điểm')).toBeInTheDocument()
    expect(back()).toHaveAttribute('href', to)
  })
  describe('khung điều hướng và hộp hỏi khi thoát', () => {
    const nav = () => screen.getByRole('navigation', { name: 'Điều hướng chính' })
    const link = () => within(nav()).getByTitle('Bài giảng')
    const play = async (at = '/bai-tap/7') => {
      const router = renderAt(at)
      await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
      await screen.findByRole('button', { name: 'Câu 3' })
      return router
    }

    test('màn giới thiệu và màn làm bài nằm trong AppShell; bấm menu khi đang làm thì hỏi', async () => {
      wire()
      const router = await play()
      expect(nav()).toBeInTheDocument()
      await userEvent.click(link())
      const dialog = await screen.findByRole('alertdialog', { name: 'Thoát khi chưa nộp bài?' })
      expect(dialog).toHaveTextContent('Câu trả lời đã lưu nháp vẫn còn; lượt làm vẫn mở và bạn có thể làm tiếp sau.')
      expect(within(dialog).getByRole('button', { name: 'Ở lại' })).toHaveFocus()
      await userEvent.click(within(dialog).getByRole('button', { name: 'Ở lại' }))
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
      expect(router.state.location.pathname).toBe('/bai-tap/7')
      await userEvent.click(link())
      await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Thoát' }))
      await waitFor(() => expect(router.state.location.pathname).toBe('/bai-giang'))
    })

    test('bấm Cài đặt khi đang làm mở bảng cài đặt gọn, không rời bài', async () => {
      wire()
      const router = await play()
      await userEvent.click(within(nav()).getByRole('button', { name: /Cài đặt/ }))
      expect(await screen.findByText('Nunito')).toBeInTheDocument()
      expect(router.state.location.pathname).toBe('/bai-tap/7')
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    })

    test('nút Quay lại của thanh đầu bài cũng bị hỏi', async () => {
      wire()
      const router = await play()
      await userEvent.click(screen.getByRole('link', { name: 'Về danh sách bài tập' }))
      expect(await screen.findByRole('alertdialog')).toBeInTheDocument()
      expect(router.state.location.pathname).toBe('/bai-tap/7')
    })

    test('màn giới thiệu rời đi không hỏi', async () => {
      wire()
      const router = renderAt('/bai-tap/7')
      await screen.findByRole('button', { name: 'Bắt đầu' })
      await userEvent.click(link())
      await waitFor(() => expect(router.state.location.pathname).toBe('/bai-giang'))
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    })

    test('nộp xong, ở màn kết quả rời đi không hỏi', async () => {
      wire()
      const router = await play()
      await userEvent.click(screen.getByRole('button', { name: 'Câu 3' }))
      await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
      await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Nộp bài' }))
      await screen.findByLabelText('Điểm')
      await userEvent.click(link())
      await waitFor(() => expect(router.state.location.pathname).toBe('/bai-giang'))
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    })
  })
})
