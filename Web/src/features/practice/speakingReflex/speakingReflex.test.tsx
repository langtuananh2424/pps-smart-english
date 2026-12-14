import { act, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { renderHook } from '@testing-library/react'
import { vi } from 'vitest'
import type { AiSession, Bank, Question } from '../types'
import type { AiOutcome } from '../useAiOutcomes'
import { ReflexSetResult, summarize } from './ReflexSetResult'
import { ReflexSetSession } from './ReflexSetSession'
import { ONSET_LEVEL, useSpeechOnset } from './useSpeechOnset'

const h = vi.hoisted(() => ({ props: null as null | { onSent: (id: number) => void; reflexMs?: () => number | null }, recording: false, start: vi.fn(), stop: vi.fn() }))
vi.mock('../ai/useAudioAnswer', () => ({
  useAudioAnswer: (p: NonNullable<typeof h.props>) => {
    h.props = p
    return { audio: null, converting: false, progress: null, error: null, reset: vi.fn(), send: vi.fn(), cancel: vi.fn(), convert: vi.fn(), rec: { recording: h.recording, elapsed: 2, level: 0, start: h.start, stop: h.stop, error: null } }
  },
}))
vi.mock('../../speaking/useRecorder', () => ({ canRecord: () => true, useRecorder: vi.fn() }))
vi.mock('../../wallet/AiCostNote', () => ({ useAiEstimate: () => ({ data: { task: 'REFLEX_SET', cost: 1, available: 3, free: false, perSet: true } }) }))

const qs: Question[] = [1, 2].map((id) => ({ id, type: 'SPEAKING_REFLEX', prompt: `Q${id}`, payload: { prompt: `Question ${id}?`, audioUrl: `https://cdn/${id}.mp3`, maxSeconds: 20 } }))

const finished = vi.fn()
function mount(refs: Record<number, AiSession | undefined> = {}, onSpoken = vi.fn()) {
  Object.defineProperty(navigator, 'mediaDevices', { value: { getUserMedia: vi.fn().mockResolvedValue({ getTracks: () => [{ stop: vi.fn() }] }) }, configurable: true })
  render(<ReflexSetSession attemptId={5} questions={qs} refs={refs} onSpoken={onSpoken} onFinished={finished} />)
  return onSpoken
}
const begin = async () => userEvent.click(await screen.findByRole('button', { name: /Bắt đầu|Làm tiếp/ }))

beforeEach(() => { h.recording = false; h.start.mockClear(); h.stop.mockClear() })
afterEach(() => vi.restoreAllMocks())

test('giới thiệu nêu số câu, thời gian và trừ 1 lượt; phát xong câu hỏi thì tự ghi âm', async () => {
  mount()
  expect(screen.getByText(/2 câu · mỗi câu tối đa 20 giây/)).toBeInTheDocument()
  expect(screen.getByText(/trừ 1 lượt chấm cho cả bộ/)).toBeInTheDocument()
  await begin()
  expect(h.start).not.toHaveBeenCalled() // còn đang phát câu hỏi
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  expect(h.start).toHaveBeenCalledTimes(1)
})

test('nghe lại: hủy bản ghi đang chạy, phát lại câu hỏi rồi ghi lại từ đầu', async () => {
  mount()
  await begin()
  h.recording = true // bản ghi đang chạy khi chuyển sang pha ghi
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  await userEvent.click(screen.getByRole('button', { name: 'Nghe lại' }))
  expect(h.stop).toHaveBeenCalled()
  expect(screen.getByText('Đang đọc câu hỏi…')).toBeInTheDocument()
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  expect(h.start).toHaveBeenCalledTimes(2)
})

test('bỏ qua sang câu sau không tạo bản nộp; nộp xong thì báo lên và hiện nút Câu tiếp', async () => {
  const onSpoken = mount()
  await begin()
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ qua' }))
  expect(screen.getByText('Question 2?')).toBeInTheDocument()
  expect(onSpoken).not.toHaveBeenCalled()
  act(() => h.props!.onSent(77))
  expect(onSpoken).toHaveBeenCalledWith(2, 77)
  expect(screen.getByText(/Đã lưu bản ghi/)).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Xong' }))
  expect(screen.getByText(/Đang nộp bài/)).toBeInTheDocument()
})

test('giới thiệu hiện số lượt còn của đúng khóa; làm xong câu cuối thì tự nộp, vào lại khi đã đủ thì không tự nộp', async () => {
  finished.mockClear()
  mount()
  expect(screen.getByText(/Bạn còn 3 lượt/)).toBeInTheDocument()
  await begin()
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ qua' }))
  expect(finished).not.toHaveBeenCalled()
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ qua' }))
  expect(finished).toHaveBeenCalledTimes(1)
  expect(screen.getByRole('status')).toHaveTextContent(/Đang nộp bài/)
})

test('tự nộp lỗi thì hiện lỗi và nút Nộp lại, bấm thì nộp lại', async () => {
  const again = vi.fn()
  Object.defineProperty(navigator, 'mediaDevices', { value: { getUserMedia: vi.fn().mockResolvedValue({ getTracks: () => [{ stop: vi.fn() }] }) }, configurable: true })
  const view = render(<ReflexSetSession attemptId={5} questions={qs} refs={{}} onSpoken={vi.fn()} onFinished={again} />)
  await begin()
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ qua' }))
  await userEvent.click(screen.getByRole('button', { name: 'Bỏ qua' }))
  expect(again).toHaveBeenCalledTimes(1)
  view.rerender(<ReflexSetSession attemptId={5} questions={qs} refs={{}} onSpoken={vi.fn()} onFinished={again} submitError="Mất mạng." />)
  expect(screen.getByRole('alert')).toHaveTextContent(/Chưa nộp được bài/)
  expect(screen.queryByText(/Đang nộp bài/)).toBeNull()
  await userEvent.click(screen.getByRole('button', { name: 'Nộp lại' }))
  expect(again).toHaveBeenCalledTimes(2)
})

test('báo trình đọc màn hình một lần khi tự ghi âm', async () => {
  mount()
  await begin()
  expect(screen.queryByText('Đang ghi âm')).toBeNull()
  fireEvent.ended(screen.getByLabelText('Câu hỏi'))
  expect(screen.getByRole('status')).toHaveTextContent('Đang ghi âm')
})

test('reflexMs tính từ lúc phát xong câu hỏi, không phải lúc recorder chạy', () => {
  const origin = { current: 1000 }
  vi.spyOn(performance, 'now').mockReturnValue(5000) // recorder bật trễ 4 giây
  const { result, rerender } = renderHook(({ lv }) => useSpeechOnset(true, lv, origin), { initialProps: { lv: 0 } })
  vi.spyOn(performance, 'now').mockReturnValue(5600)
  rerender({ lv: ONSET_LEVEL + 0.1 })
  vi.spyOn(performance, 'now').mockReturnValue(5750)
  rerender({ lv: ONSET_LEVEL + 0.2 })
  expect(result.current()).toBe(4600) // 5600 - 1000
})

test('vào lại thì tiếp ở câu đầu chưa có bản ghi', async () => {
  mount({ 1: { questionId: 1, kind: 'SPEAKING', id: 9, status: 'GRADING' } })
  await begin()
  expect(screen.getByText('Question 2?')).toBeInTheDocument()
})

test('micro bị chặn thì báo lỗi và cho thử lại', async () => {
  mount()
  ;(navigator.mediaDevices.getUserMedia as ReturnType<typeof vi.fn>).mockRejectedValue(new Error('denied'))
  await begin()
  expect(screen.getByRole('alert')).toHaveTextContent(/micro/)
  expect(screen.getByRole('button', { name: 'Thử lại' })).toBeInTheDocument()
})

test('đo thời gian đến tiếng nói đầu tiên, ghi lại thì đo lại', () => {
  vi.spyOn(performance, 'now').mockReturnValue(1000)
  const { result, rerender } = renderHook(({ rec, level }) => useSpeechOnset(rec, level), { initialProps: { rec: true, level: 0 } })
  vi.spyOn(performance, 'now').mockReturnValue(1800)
  rerender({ rec: true, level: ONSET_LEVEL + 0.1 })
  expect(result.current()).toBeNull() // mới một mẫu
  vi.spyOn(performance, 'now').mockReturnValue(1950)
  rerender({ rec: true, level: ONSET_LEVEL + 0.2 })
  expect(result.current()).toBe(800)
  rerender({ rec: false, level: 0 })
  rerender({ rec: true, level: 0 })
  expect(result.current()).toBeNull()
})

test('tổng hợp kết quả bộ và hiện nhãn từng câu', () => {
  const r = (pron: number, band: number, ms: number, speed: 'FAST' | 'SLOW', meaning: 'RIGHT' | 'WRONG') => ({
    status: 'GRADED' as const, transcript: 'hi', pronunciationScore: pron, fluency: { wordsPerMinute: 1, longPauses: 0, pausesPerMinute: 0, speechRatio: 1, band },
    reflex: { ms, speed, meaning },
  })
  const a = r(0.8, 6, 1000, 'FAST', 'RIGHT'), b = r(0.6, 5, 3000, 'SLOW', 'WRONG')
  const s = summarize([a, b])
  expect(s).toEqual({ pronunciation: 70, fluency: 5.5, rightCount: 1, reflexMs: 2000 })
  const outcomes = new Map<number, AiOutcome>([
    [1, { session: { questionId: 1, kind: 'SPEAKING', id: 1, status: 'GRADED' }, speaking: { id: 1, questionId: 1, status: 'GRADED', result: a, createdAt: '' } }],
    [2, { session: { questionId: 2, kind: 'SPEAKING', id: 2, status: 'NOT_SUBMITTED' } }],
  ])
  render(<ReflexSetResult bank={{ id: 1, title: 'B', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions: qs }} outcomes={outcomes} ready />)
  expect(screen.getByText('Đúng ý', { selector: 'span' })).toBeInTheDocument()
  expect(screen.getByText('Nhanh')).toBeInTheDocument()
  expect(screen.getByText('Bỏ qua')).toBeInTheDocument()
})
