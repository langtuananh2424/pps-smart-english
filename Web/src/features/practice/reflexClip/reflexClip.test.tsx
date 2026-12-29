import { QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { vi } from 'vitest'
import { makeQueryClient } from '../../../lib/queryClient'
import { apiError, json, mockApi } from '../../../testUtils'
import type { BankGroup } from '../types'
import type { ClipView } from './api'
import { ReflexClipSession } from './ReflexClipSession'

const h = vi.hoisted(() => ({
  onRecorded: null as null | ((b: Blob) => void),
  recStart: vi.fn(), recStop: vi.fn(), level: 0, recording: false,
  audioStart: vi.fn(),
  onQuota: null as null | (() => void),
  audio: null as unknown, send: vi.fn(),
  mark: null as null | (() => void),
}))
vi.mock('../../speaking/useRecorder', () => ({
  canRecord: () => true,
  useRecorder: (_max: number, onRecorded: (b: Blob) => void) => {
    h.onRecorded = onRecorded
    return { recording: h.recording, elapsed: 0, level: h.level, error: null, start: h.recStart, stop: h.recStop }
  },
}))
vi.mock('../ai/useAudioAnswer', () => ({
  useAudioAnswer: (p: { onQuota: () => void }) => (h.onQuota = p.onQuota, { audio: h.audio, converting: false, progress: null, error: null, reset: vi.fn(), send: h.send, cancel: vi.fn(), convert: vi.fn(),
    rec: { recording: false, elapsed: 0, level: 0, start: h.audioStart, stop: vi.fn(), error: null } }),
}))
vi.mock('../reflex/ReflexVideo', () => ({
  ReflexVideo: ({ onMark }: { onMark: () => void }) => { h.mark = onMark; return <div aria-label="Video đề" /> },
}))

const group = { id: 3, title: null, instruction: null, passageHtml: null, sortOrder: 0, hasAudio: false, audioDurationMs: null, videoYoutubeId: 'abc' } as BankGroup
const base = (o: Partial<ClipView>): ClipView => ({
  stage: 'WRITE', round: 1, maxRounds: 3, pending: false, openQuestionIds: [1, 2], maxAnswerChars: 500, rehearseVoicedRatio: 0.5, rehearseSecondsPerWord: 0.4,
  questions: [
    { questionId: 1, prompt: 'What is your favourite sport?', at: 12.3, maxSeconds: 30, rehearsed: false },
    { questionId: 2, prompt: 'Why do you like it?', at: 40.5, maxSeconds: 30, rehearsed: false, hint: 'Nêu lý do' },
  ],
  ...o,
})

const finished = vi.fn()
const mount = () => {
  Object.defineProperty(navigator, 'mediaDevices', { value: { getUserMedia: vi.fn().mockResolvedValue({ getTracks: () => [{ stop: vi.fn() }] }) }, configurable: true })
  render(<QueryClientProvider client={makeQueryClient()}><ReflexClipSession attemptId={5} group={group} refs={{}} onSpoken={vi.fn()} onFinished={finished} /></QueryClientProvider>, { wrapper: MemoryRouter })
}

beforeEach(() => { h.audio = null; h.recStart.mockClear(); h.audioStart.mockClear(); h.level = 0; h.recording = false; finished.mockClear() })
afterEach(() => vi.unstubAllGlobals())

test('bước viết: Cam hỏi lần lượt, trả lời xong câu cuối thì nộp cả vòng một lần và báo đang chấm', async () => {
  const sent: unknown[] = []
  mockApi({
    '/api/attempts/5/reflex-clip': () => json(200, base({})),
    '/api/attempts/5/reflex-clip/rounds': (body) => { sent.push(body); return json(200, base({ pending: true, openQuestionIds: [] })) },
  })
  mount()
  expect(await screen.findByText('What is your favourite sport?')).toBeInTheDocument()
  expect(screen.queryByText('Why do you like it?')).not.toBeInTheDocument() // hỏi từng câu
  await userEvent.type(screen.getByLabelText('Câu trả lời của bạn'), 'I like football.{Enter}')
  expect(screen.getByText('Why do you like it?')).toBeInTheDocument()
  expect(screen.getByText('Gợi ý: Nêu lý do')).toBeInTheDocument()
  await userEvent.type(screen.getByLabelText('Câu trả lời của bạn'), 'Because it is fun.')
  await userEvent.click(screen.getByRole('button', { name: 'Gửi để Cam chấm' }))
  expect(await screen.findByText(/Cam đang chấm bài/)).toBeInTheDocument()
  expect(sent).toEqual([{ answers: [{ questionId: 1, text: 'I like football.' }, { questionId: 2, text: 'Because it is fun.' }] }])
})

test('bước viết hết lượt: báo kèm link mua thêm lượt, vẫn gửi lại được', async () => {
  mockApi({
    '/api/attempts/5/reflex-clip': () => json(200, base({ openQuestionIds: [1] })),
    '/api/attempts/5/reflex-clip/rounds': () => apiError(402, 'hết'),
  })
  mount()
  await userEvent.type(await screen.findByLabelText('Câu trả lời của bạn'), 'I like football.{Enter}')
  expect(await screen.findByRole('link', { name: 'Mua thêm lượt' })).toHaveAttribute('href', '/vi-luot/mua-them')
  expect(screen.getByRole('button', { name: 'Gửi lại' })).toBeEnabled()
})

test('bước nói theo clip hết lượt: báo kèm link mua thêm lượt, mua xong gửi lại được bản ghi', async () => {
  mockApi({ '/api/attempts/5/reflex-clip': () => json(200, base({ stage: 'PERFORM', openQuestionIds: [] })) })
  mount()
  await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
  await screen.findByLabelText('Video đề')
  h.audio = { wav: new Blob(), url: 'blob:x', seconds: 2 }
  act(() => h.onQuota?.())
  expect(screen.getByRole('link', { name: 'Mua thêm lượt' })).toHaveAttribute('href', '/vi-luot/mua-them')
  h.send.mockClear()
  await userEvent.click(screen.getByRole('button', { name: 'Gửi lại' }))
  expect(h.send).toHaveBeenCalledTimes(1)
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

test('vòng sau chỉ hỏi lại câu chưa đạt, kèm kết quả vòng trước', async () => {
  mockApi({
    '/api/attempts/5/reflex-clip': () => json(200, base({
      round: 2, openQuestionIds: [2],
      questions: [
        { questionId: 1, prompt: 'What is your favourite sport?', at: 12.3, maxSeconds: 30, rehearsed: false, answer: 'I like football.', round: 1, passed: true, note: 'Tốt.' },
        { questionId: 2, prompt: 'Why do you like it?', at: 40.5, maxSeconds: 30, rehearsed: false, answer: 'fun', round: 1, passed: false, note: 'Cần câu đầy đủ.' },
      ],
    })),
  })
  mount()
  expect(await screen.findByText(/Mình hỏi lại 1 câu chưa đạt/)).toBeInTheDocument()
  expect(screen.getByText(/✗ Why do you like it\? · Cần câu đầy đủ\./)).toBeInTheDocument()
  expect(screen.getByText('Câu 1/1 · vòng 2/3')).toBeInTheDocument()
})

test('xong bước viết: xem tổng hợp có bản sửa, rồi tập nói; đọc chưa đủ lâu thì chưa tính', async () => {
  const marked: string[] = []
  const q = [
    { questionId: 1, prompt: 'What is your favourite sport?', at: 12.3, maxSeconds: 30, rehearsed: false, answer: 'I like football.', round: 1, passed: true },
    { questionId: 2, prompt: 'Why do you like it?', at: 40.5, maxSeconds: 30, rehearsed: false, answer: 'fun', round: 3, passed: false, correction: 'Because it is fun.' },
  ]
  mockApi({
    '/api/attempts/5/reflex-clip': () => json(200, base({ stage: 'REHEARSE', round: 3, openQuestionIds: [], questions: q })),
    '/api/attempts/5/reflex-clip/rehearsals/1': () => { marked.push('1'); return json(200, base({ stage: 'REHEARSE', questions: q })) },
  })
  mount()
  expect(await screen.findByText('Because it is fun.')).toBeInTheDocument() // bản sửa ở tổng hợp
  await userEvent.click(screen.getByRole('button', { name: 'Sang bước tập nói' }))
  expect(screen.getByText('Đọc câu bạn đã viết')).toBeInTheDocument()
  expect(screen.getByText('I like football.')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Bắt đầu đọc' }))
  expect(h.recStart).toHaveBeenCalled()
  act(() => h.onRecorded?.(new Blob())) // không có tiếng nào
  expect(screen.getByText('Mình chưa nghe rõ bạn đọc, thử lại nhé.')).toBeInTheDocument()
  expect(marked).toEqual([])
})

test('bước nói: video dừng ở mốc thì học viên tự bấm ghi âm, không tự ghi', async () => {
  mockApi({ '/api/attempts/5/reflex-clip': () => json(200, base({ stage: 'PERFORM', openQuestionIds: [] })) })
  mount()
  await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
  expect(screen.getByText('ĐANG PHÁT CLIP')).toBeInTheDocument()
  act(() => h.mark?.())
  expect(h.audioStart).not.toHaveBeenCalled()
  await userEvent.click(screen.getByRole('button', { name: 'Bắt đầu ghi âm' }))
  expect(h.audioStart).toHaveBeenCalledTimes(1)
})
