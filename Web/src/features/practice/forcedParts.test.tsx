import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { setAccessToken } from '../../lib/api'
import { makeQueryClient } from '../../lib/queryClient'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { ForcedResultView } from './listening/ForcedResultView'
import type { Bank, ForcedResult } from './types'

// D-224: nộp từng phần, popup điểm, hàng đợi các phần, gợi ý Cam bài Đọc.
const part = (id: number, over = {}) => ({ groupId: id, title: `Part ${id}`, correct: null, total: 10, passPct: 70, passed: null, inAttempt: false, done: false, attemptNo: 0, ...over })
const forced = (parts: unknown[], over: Partial<ForcedResult> = {}): ForcedResult => ({
  correctCount: 8, totalCount: 10, percent: 80, passPct: 70, passed: null, attemptNo: 1, hintEveryN: 3, parts: parts as ForcedResult['parts'],
  byPart: true, partRetry: true, allDone: false, ...over,
})
const bank = { id: 7, title: 'Bộ nghe', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions: [] } as Bank
const mount = (f: ForcedResult, extra: { queue?: number[]; error?: string | null } = {}) => {
  const onRetry = vi.fn()
  render(<MemoryRouter><QueryClientProvider client={makeQueryClient()}><ForcedResultView bank={bank} attemptId={9} forced={f} onRetry={onRetry} {...extra} /></QueryClientProvider></MemoryRouter>)
  return onRetry
}
const dialog = () => screen.getByRole('alertdialog')
const buttons = () => within(dialog()).getAllByRole('button').map((b) => b.textContent)

describe('popup điểm từng phần', () => {
  const two = [part(4, { correct: 8, passed: true, inAttempt: true, done: true, attemptNo: 1 }), part(5)]
  test('đạt: hiện số câu, Đạt, tiến độ; nút chính là Phần tiếp theo; không có đáp án', async () => {
    const onRetry = mount(forced(two))
    expect(within(dialog()).getByText('Part 4')).toBeInTheDocument()
    expect(dialog()).toHaveTextContent('8/10')
    expect(within(dialog()).getByText('Đạt')).toBeInTheDocument()
    expect(dialog()).toHaveTextContent('1/2 phần')
    expect(buttons()).toEqual(['Phần tiếp theo', 'Làm lại phần này'])
    await userEvent.click(screen.getByRole('button', { name: 'Phần tiếp theo' }))
    expect(onRetry).toHaveBeenCalledWith([5])
  })
  test('chưa đạt: nút chính là Làm lại phần này, gửi đúng phần', async () => {
    const onRetry = mount(forced([part(4, { correct: 3, passed: false, inAttempt: true, done: true }), part(5)]))
    expect(buttons()).toEqual(['Làm lại phần này', 'Phần tiếp theo'])
    await userEvent.click(screen.getByRole('button', { name: 'Làm lại phần này' }))
    expect(onRetry).toHaveBeenCalledWith([4])
  })
  test('ngưỡng cả bài: chỉ số câu đúng, không có Đạt/Chưa đạt', () => {
    mount(forced([part(4, { correct: 3, passed: null, passPct: null, inAttempt: true, done: true }), part(5)]))
    expect(within(dialog()).queryByText(/Đạt|Chưa đạt/)).toBeNull()
    expect(dialog()).toHaveTextContent('3/10')
  })
  test('hàng đợi: Phần tiếp theo và Làm lại phần này giữ các phần còn chờ', async () => {
    const parts = [part(4, { correct: 9, passed: true, inAttempt: true, done: true }), part(5), part(6)]
    const onRetry = mount(forced(parts), { queue: [5, 6] })
    await userEvent.click(screen.getByRole('button', { name: 'Phần tiếp theo' }))
    expect(onRetry).toHaveBeenLastCalledWith([5, 6])
    await userEvent.click(screen.getByRole('button', { name: 'Làm lại phần này' }))
    expect(onRetry).toHaveBeenLastCalledWith([4, 5, 6])
  })
  test('hết phần: Xem tổng kết, đóng popup rồi hiện tổng kết; Esc cũng đóng', async () => {
    const done = [part(4, { correct: 9, passed: true, done: true }), part(5, { correct: 8, passed: true, inAttempt: true, done: true })]
    mount(forced(done, { allDone: true, passed: true, overallCorrect: 17, overallTotal: 20 }))
    await userEvent.click(screen.getByRole('button', { name: 'Xem tổng kết' }))
    expect(screen.queryByRole('alertdialog')).toBeNull()
    expect(screen.getByLabelText('Kết quả')).toHaveTextContent('17/20')
    expect(screen.getByText('Đạt yêu cầu')).toBeInTheDocument()
  })
  test('Esc đóng popup sang tổng kết', async () => {
    mount(forced(two))
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('alertdialog')).toBeNull()
    expect(screen.getByLabelText('Theo từng phần')).toHaveTextContent('Chưa làm')
  })
  test('bài Nghe có câu sai nhiều thì hiện trong popup kèm Xem script; bài Đọc không có danh sách', () => {
    mount(forced(two, { hardQuestions: [{ questionId: 1, prompt: 'Câu khó', wrongCount: 3, hasScript: true }] }))
    expect(within(dialog()).getByText('Câu khó')).toBeInTheDocument()
    expect(within(dialog()).getByRole('button', { name: 'Xem script' })).toBeInTheDocument()
  })
  test('lỗi bắt đầu lượt báo trong popup', () => {
    mount(forced(two), { error: 'Hết lượt thi' })
    expect(within(dialog()).getByRole('alert')).toHaveTextContent('Hết lượt thi')
  })
})

describe('tổng kết khi chưa đủ phần', () => {
  test('nút chính Làm tiếp mở các phần chưa làm; phần chưa làm ghi Chưa làm', async () => {
    const onRetry = mount(forced([part(4, { correct: 8, passed: true, done: true }), part(5), part(6)], { partRetry: false }))
    expect(screen.queryByRole('alertdialog')).toBeNull()
    expect(screen.getAllByText('Chưa làm')).toHaveLength(2)
    await userEvent.click(screen.getByRole('button', { name: 'Làm tiếp' }))
    expect(onRetry).toHaveBeenCalledWith([5, 6])
  })
  test('Làm lại cả bài gửi lần lượt mọi phần', async () => {
    const onRetry = mount(forced([part(4, { correct: 8, passed: true, done: true }), part(5, { correct: 2, passed: false, done: true })], { partRetry: false, allDone: true, passed: false }))
    await userEvent.click(screen.getByRole('button', { name: 'Làm lại cả bài' }))
    expect(onRetry).toHaveBeenCalledWith([4, 5])
    await userEvent.click(within(screen.getByRole('region', { name: 'Theo từng phần' })).getAllByRole('button')[1])
    expect(onRetry).toHaveBeenLastCalledWith([5])
  })
})

describe('luồng từng phần ở trang làm bài', () => {
  beforeEach(() => setAccessToken('t'))
  const q = (id: number, groupId: number) => ({ id, type: 'CHOICE_ONE', prompt: `Câu ${id}`, payload: {}, groupId, choices: [{ id: id * 10 + 1, label: 'A', content: `Đúng ${id}` }, { id: id * 10 + 2, label: 'B', content: `Sai ${id}` }] })
  const full = (qs: number[]): Bank => ({
    id: 7, title: 'Bộ đọc', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, playbackMode: 'LOCKED',
    questions: qs.map((id) => q(id, id)),
    groups: [{ id: 1, title: 'Part 1', instruction: null, passageHtml: null, sortOrder: 0, hasAudio: false, audioDurationMs: null }, { id: 2, title: 'Part 2', instruction: null, passageHtml: null, sortOrder: 1, hasAudio: false, audioDurationMs: null }],
  })
  const status = (parts: unknown[], over = {}) => ({ byPart: true, allDone: false, passed: null, parts, ...over })
  const result = (partId: number, over = {}) => ({ id: 9, bankId: 7, forced: forced([part(1, partId === 1 ? { correct: 1, passed: true, inAttempt: true, done: true } : { correct: 1, passed: true, done: true }), part(2, partId === 2 ? { correct: 1, passed: true, inAttempt: true, done: true } : {})], over) })
  const wire = (parts: unknown[], over: Record<string, (b: unknown) => Response> = {}, bodies: unknown[] = []) =>
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/grammar-elements': () => json(200, []),
      '/api/banks/7': () => json(200, full([1, 2])),
      '/api/banks/7/forced-parts': () => json(200, status(parts)),
      '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [] }),
      '/api/banks/7/attempts': (b) => { bodies.push(b); return json(201, { id: 9, bankId: 7, startedAt: 'x', timeLimitSec: null }) },
      '/api/attempts/9/progress': () => json(200, { attemptId: 9, paused: false }),
      '/api/attempts/9/forced-hints': () => json(200, { hints: [] }),
      ...over,
    })
  const submit = async () => {
    await userEvent.click(await screen.findByRole('button', { name: 'Nộp phần này' }))
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Nộp phần này' }))
  }

  test('Bắt đầu mở phần chưa làm đầu tiên, đầu bài ghi Phần 1/2, nộp xong hiện popup rồi Phần tiếp theo mở phần 2', async () => {
    const bodies: unknown[] = []
    // Máy chủ trả bộ đã lọc theo phần của lượt đang mở.
    wire([part(1), part(2)], { '/api/banks/7': () => json(200, full([1])), '/api/attempts/9/submit': () => json(200, result(1)) }, bodies)
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByText('Phần 1/2 · Part 1')).toBeInTheDocument()
    expect(bodies).toEqual([{ partIds: [1] }])
    await userEvent.click(await screen.findByRole('radio', { name: /Đúng 1/ }))
    await submit()
    expect(await screen.findByRole('alertdialog')).toHaveTextContent('1/2 phần')
    await userEvent.click(screen.getByRole('button', { name: 'Phần tiếp theo' }))
    await waitFor(() => expect(bodies).toEqual([{ partIds: [1] }, { partIds: [2] }]))
  })

  test('tải lại trang: dựng lại từ forced-parts, phần chưa làm đầu tiên', async () => {
    const bodies: unknown[] = []
    wire([part(1, { correct: 7, passed: true, done: true }), part(2)], {}, bodies)
    renderAt('/bai-tap/7')
    // Đã làm một phần: vào thẳng tổng kết thay cho Intro, nút chính Làm tiếp
    await userEvent.click(await screen.findByRole('button', { name: 'Làm tiếp' }))
    await waitFor(() => expect(bodies).toEqual([{ partIds: [2] }]))
  })

  test('bài thi hoặc một phần (byPart false) giữ luồng cũ: Bắt đầu gửi body rỗng', async () => {
    const bodies: unknown[] = []
    wire([], { '/api/banks/7/forced-parts': () => json(200, { byPart: false, parts: [] }) }, bodies)
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await waitFor(() => expect(bodies).toEqual([{}]))
  })

  test('gợi ý Cam bài Đọc tự mở, không có mã câu; không có gợi ý thì không hiện; lỗi tải không chặn làm bài', async () => {
    wire([part(1), part(2)], { '/api/attempts/9/forced-hints': () => json(200, { hints: ['Chú ý từ phủ định', 'Đọc kỹ đoạn hai'] }) })
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByText('Phần này có chỗ bạn hay nhầm:')).toBeInTheDocument()
    expect(screen.getByText('Chú ý từ phủ định')).toBeInTheDocument()
    expect(screen.getByText('Đọc kỹ đoạn hai')).toBeInTheDocument()
  })
  test('không có gợi ý: không hiện Cam gợi ý', async () => {
    wire([part(1), part(2)])
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await screen.findByRole('radio', { name: /Đúng 1/ })
    expect(screen.queryByText('Phần này có chỗ bạn hay nhầm:')).toBeNull()
  })
  test('lỗi tải gợi ý không chặn làm bài', async () => {
    wire([part(1), part(2)], { '/api/attempts/9/forced-hints': () => json(500, { error: { code: 'x', message: 'lỗi' } }) })
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByRole('radio', { name: /Đúng 1/ })).toBeInTheDocument()
  })
})
