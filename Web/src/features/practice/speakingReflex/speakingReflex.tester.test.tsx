import { act, fireEvent, render, renderHook, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { vi } from 'vitest'
import type { AiSession, Bank, Question } from '../types'
import type { AiOutcome } from '../useAiOutcomes'
import { ReflexSetResult } from './ReflexSetResult'
import { ReflexSetSession } from './ReflexSetSession'

// Tester (#28, D-183, D-197, D-198): luồng phiên làm bộ, lỗi mạng, im lặng, hết lượt, số lượt ở màn giới thiệu, a11y, không chữ "AI".

type Hook = { audio: unknown; error: string | null; progress: number | null; send: ReturnType<typeof vi.fn> }
const h = vi.hoisted(() => ({
  props: null as null | { onSent: (id: number) => void; onSilent?: () => void; onQuota: (e: unknown) => void },
  state: { audio: null, error: null, progress: null, send: vi.fn() } as Hook,
  recording: false,
}))
vi.mock('../ai/useAudioAnswer', () => ({
  useAudioAnswer: (p: NonNullable<typeof h.props>) => {
    h.props = p
    return { ...h.state, converting: false, reset: vi.fn(), cancel: vi.fn(), convert: vi.fn(), rec: { recording: h.recording, elapsed: 3, level: 0, start: vi.fn(), stop: vi.fn(), error: null } }
  },
}))
vi.mock('../../speaking/useRecorder', () => ({ canRecord: () => true, useRecorder: vi.fn() }))
vi.mock('../../wallet/AiCostNote', () => ({ useAiEstimate: () => ({ data: { task: 'REFLEX_SET', cost: 1, available: 3, free: false, perSet: true } }) }))

const qs: Question[] = [1, 2].map((id) => ({ id, type: 'SPEAKING_REFLEX', prompt: `Q${id}`, payload: { prompt: `Question ${id}?`, audioUrl: `https://cdn/${id}.mp3`, maxSeconds: 20 } }))
const bank: Bank = { id: 1, title: 'B', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions: qs }

function mount(refs: Record<number, AiSession | undefined> = {}) {
  Object.defineProperty(navigator, 'mediaDevices', { value: { getUserMedia: vi.fn().mockResolvedValue({ getTracks: () => [{ stop: vi.fn() }] }) }, configurable: true })
  const onSpoken = vi.fn()
  const view = render(<ReflexSetSession attemptId={5} questions={qs} refs={refs} onSpoken={onSpoken} />, { wrapper: MemoryRouter })
  return { onSpoken, view }
}
const begin = async () => userEvent.click(await screen.findByRole('button', { name: /Bắt đầu|Làm tiếp/ }))

beforeEach(() => { h.state = { audio: null, error: null, progress: null, send: vi.fn() }; h.recording = false })
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks() })

test('màn giới thiệu cho biết số lượt còn (đặc tả mục 2.1; /api/me/quota/estimate qua useAiEstimate)', () => {
  mount()
  expect(screen.getByText(/còn\s*3\s*lượt/i)).toBeInTheDocument()
})

test('không có chữ "AI" ở màn giới thiệu, màn câu hỏi và màn kết quả', async () => {
  const { view } = mount()
  expect(view.container.textContent).not.toMatch(/\bAI\b/)
  await begin()
  expect(view.container.textContent).not.toMatch(/\bAI\b/)
  view.unmount()
  const r = render(<ReflexSetResult bank={bank} outcomes={new Map()} ready />)
  expect(r.container.textContent).not.toMatch(/\bAI\b/)
})

test('khi bắt đầu ghi âm, trình đọc màn hình được báo (vùng status/live)', async () => {
  mount()
  await begin()
  h.recording = true
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  const live = screen.queryAllByRole('status').map((n) => n.textContent ?? '')
  expect(live.some((t) => /Đang ghi âm/.test(t))).toBe(true)
})

test('mất mạng khi gửi: hiện lỗi và nút Gửi lại, bấm thì gửi lại bản ghi đang giữ', async () => {
  mount()
  await begin()
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  h.state = { ...h.state, audio: { wav: new Blob(), url: 'blob:x', seconds: 2 }, error: 'Mất kết nối, thử lại.' }
  await userEvent.click(screen.getByRole('button', { name: 'Nghe lại' })) // re-render với trạng thái lỗi
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  const retry = screen.getByRole('button', { name: 'Gửi lại' })
  h.state.send.mockClear()
  await userEvent.click(retry)
  expect(h.state.send).toHaveBeenCalledTimes(1)
  expect(screen.getByRole('alert')).toHaveTextContent('Mất kết nối')
})

test('bản ghi im lặng: báo câu được bỏ qua, không báo nộp, tự sang câu sau 3 giây', async () => {
  const { onSpoken } = mount()
  await begin()
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  vi.useFakeTimers()
  act(() => h.props!.onSilent!())
  expect(screen.getByRole('status')).toHaveTextContent(/bỏ qua/)
  expect(onSpoken).not.toHaveBeenCalled()
  act(() => { vi.advanceTimersByTime(3000) })
  expect(screen.getByText('Question 2?')).toBeInTheDocument()
})

test('hết lượt khi gửi bản ghi: báo hết lượt', async () => {
  mount()
  await begin()
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  h.state = { ...h.state, audio: { wav: new Blob(), url: 'blob:x', seconds: 2 } }
  act(() => h.props!.onQuota({ status: 402 }))
  expect(screen.getByRole('alert')).toHaveTextContent(/hết lượt/)
  expect(screen.getByRole('link', { name: 'Mua thêm lượt' })).toHaveAttribute('href', '/vi-luot/mua-them')
  h.state.send.mockClear()
  await userEvent.click(screen.getByRole('button', { name: 'Gửi lại' }))
  expect(h.state.send).toHaveBeenCalledTimes(1)
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

test('nút điều khiển có tên truy cập được bằng bàn phím', async () => {
  mount()
  await begin()
  for (const name of ['Nghe lại', 'Bỏ qua']) {
    const b = screen.getByRole('button', { name })
    b.focus()
    expect(b).toHaveFocus()
  }
})

test('đã gửi đủ mọi câu thì vào lại không ghi thêm, chỉ nhắc nộp bài', () => {
  mount({ 1: { questionId: 1, kind: 'SPEAKING', id: 9, status: 'GRADING' }, 2: { questionId: 2, kind: 'SPEAKING', id: 10, status: 'GRADED' } })
  expect(screen.getByRole('status')).toHaveTextContent(/Nộp bài/)
  expect(screen.queryByRole('button', { name: /Bắt đầu|Làm tiếp/ })).toBeNull()
})

test('kết quả: câu chấm lỗi hoặc im lặng có nhãn "Chưa chấm được"/"Không chấm" (đặc tả mục 3, 4)', () => {
  const outcomes = new Map<number, AiOutcome>([
    [1, { session: { questionId: 1, kind: 'SPEAKING', id: 1, status: 'FAILED' } }],
    [2, { session: { questionId: 2, kind: 'SPEAKING', id: 2, status: 'NOT_SUBMITTED' } }],
  ])
  render(<ReflexSetResult bank={bank} outcomes={outcomes} ready />)
  expect(screen.getByText(/Chưa chấm được|Không chấm/)).toBeInTheDocument()
})

test('useSpeechOnset không trả số âm hay NaN', async () => {
  const { useSpeechOnset } = await import('./useSpeechOnset')
  vi.spyOn(performance, 'now').mockReturnValue(5000)
  const { result, rerender } = renderHook(({ rec, level }) => useSpeechOnset(rec, level), { initialProps: { rec: true, level: 1 } })
  rerender({ rec: true, level: 0.9 })
  const ms = result.current()
  expect(ms === null || (Number.isFinite(ms) && ms >= 0)).toBe(true)
})

// ---- Sau sửa (mục 9): tự nộp khi câu cuối xong ----
test('tự nộp đúng một lần khi xong câu cuối; vào lại khi đã gửi đủ thì không tự nộp', async () => {
  Object.defineProperty(navigator, 'mediaDevices', { value: { getUserMedia: vi.fn().mockResolvedValue({ getTracks: () => [{ stop: vi.fn() }] }) }, configurable: true })
  const onFinished = vi.fn()
  const v = render(<ReflexSetSession attemptId={5} questions={qs} refs={{}} onSpoken={vi.fn()} onFinished={onFinished} />)
  await begin()
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ qua' }))
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ qua' }))
  expect(onFinished).toHaveBeenCalledTimes(1)
  v.rerender(<ReflexSetSession attemptId={5} questions={qs} refs={{}} onSpoken={vi.fn()} onFinished={onFinished} />)
  expect(onFinished).toHaveBeenCalledTimes(1)
  v.unmount()
  const again = vi.fn()
  render(<ReflexSetSession attemptId={5} questions={qs} refs={{ 1: { questionId: 1, kind: 'SPEAKING', id: 9, status: 'GRADING' }, 2: { questionId: 2, kind: 'SPEAKING', id: 10, status: 'GRADING' } }} onSpoken={vi.fn()} onFinished={again} />)
  expect(again).not.toHaveBeenCalled()
})

test('đang tải bản ghi câu cuối thì không bỏ qua được (không tự nộp khi bản ghi chưa lên)', async () => {
  const onFinished = vi.fn()
  Object.defineProperty(navigator, 'mediaDevices', { value: { getUserMedia: vi.fn().mockResolvedValue({ getTracks: () => [{ stop: vi.fn() }] }) }, configurable: true })
  render(<ReflexSetSession attemptId={5} questions={[qs[0]]} refs={{}} onSpoken={vi.fn()} onFinished={onFinished} />)
  await begin()
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  h.state = { ...h.state, audio: { wav: new Blob(), url: 'blob:x', seconds: 2 }, progress: 40 }
  await userEvent.click(screen.getByRole('button', { name: 'Nghe lại' })).catch(() => {})
  const skip = screen.getByRole('button', { name: 'Bỏ qua' })
  expect(skip).toBeDisabled()
  expect(onFinished).not.toHaveBeenCalled()
})

// ---- Lần sửa cuối ----
test('giữ bản ghi chưa gửi (lỗi mạng): Bỏ qua bị khóa, Gửi lại và Nghe lại vẫn bấm được', async () => {
  mount()
  await begin()
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  h.state = { ...h.state, audio: { wav: new Blob(), url: 'blob:x', seconds: 2 }, error: 'Mất kết nối.' }
  await userEvent.click(screen.getByRole('button', { name: 'Nghe lại' }))
  expect(screen.getByRole('button', { name: 'Bỏ qua' })).toBeDisabled()
  expect(screen.getByRole('button', { name: 'Nghe lại' })).toBeEnabled()
  expect(screen.getByRole('button', { name: 'Gửi lại' })).toBeEnabled()
})

test('tự nộp lỗi: báo "Chưa nộp được bài" một lần và nút Nộp lại gọi nộp tiếp', async () => {
  Object.defineProperty(navigator, 'mediaDevices', { value: { getUserMedia: vi.fn().mockResolvedValue({ getTracks: () => [{ stop: vi.fn() }] }) }, configurable: true })
  const onFinished = vi.fn()
  const v = render(<ReflexSetSession attemptId={5} questions={[qs[0]]} refs={{}} onSpoken={vi.fn()} onFinished={onFinished} />)
  await begin()
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ qua' }))
  expect(onFinished).toHaveBeenCalledTimes(1)
  v.rerender(<ReflexSetSession attemptId={5} questions={[qs[0]]} refs={{}} onSpoken={vi.fn()} onFinished={onFinished} submitError="Mất kết nối." />)
  expect(screen.getAllByRole('alert')).toHaveLength(1)
  expect(screen.getByRole('alert')).toHaveTextContent('Chưa nộp được bài. Mất kết nối.')
  await userEvent.click(screen.getByRole('button', { name: 'Nộp lại' }))
  expect(onFinished).toHaveBeenCalledTimes(2)
  v.rerender(<ReflexSetSession attemptId={5} questions={[qs[0]]} refs={{}} onSpoken={vi.fn()} onFinished={onFinished} submitError={null} />)
  expect(screen.getByRole('status')).toHaveTextContent(/Đang nộp bài/)
})
