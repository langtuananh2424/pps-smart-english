import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { PronunciationProvider, type PronunciationDeps } from '../../pronunciation/context'
import type { PronunciationEngine } from '../../pronunciation/engine'
import { EngineError, type WordResult } from '../../pronunciation/protocol'
import { RecorderError, type Recorder } from '../../pronunciation/recorder'
import { describeAnswer } from '../describe'
import type { Answer, Question } from '../types'
import { PronounceWord, pronounceAnswered } from './PronounceWord'
import { isAnswerable, rendererOf } from './registry'

const question: Question = { id: 9, type: 'PRONOUNCE_WORD', prompt: 'Đọc to từ sau.', payload: { word: 'cat', phones: 'k æ t' } }
const result: WordResult = {
  wordScore: 82.4,
  deviation: 0.1,
  phones: [
    { phone: 'k', gop: -0.05, score: 95, heardAs: null },
    { phone: 'æ', gop: -0.9, score: 54, heardAs: 'ɛ' },
    { phone: 't', gop: -0.02, score: 98, heardAs: null },
  ],
}

function fakeEngine(over: Partial<PronunciationEngine> = {}) {
  return { warmup: vi.fn(async () => {}), score: vi.fn(async (_a: Float32Array, _p: string) => result), ...over }
}

function fakeRecorder(fail?: RecorderError): Recorder {
  return {
    start: vi.fn(async () => {
      if (fail) throw fail
      let finish: (a: Float32Array) => void = () => {}
      return { result: new Promise<Float32Array>((res) => (finish = res)), stop: vi.fn(() => finish(new Float32Array(16000))), cancel: vi.fn() }
    }),
  }
}

function setup(opts: { engine?: ReturnType<typeof fakeEngine>; recorder?: Recorder; supported?: boolean; disabled?: boolean; q?: Question } = {}) {
  const engine = opts.engine ?? fakeEngine()
  const changes: (Answer | undefined)[] = []
  const deps: PronunciationDeps = { supported: () => opts.supported ?? true, engine: () => engine, recorder: () => opts.recorder ?? fakeRecorder() }
  function Host() {
    const [value, setValue] = useState<Answer | undefined>()
    return (
      <PronounceWord
        question={opts.q ?? question}
        value={value}
        disabled={opts.disabled}
        onChange={(v) => {
          changes.push(v)
          setValue(v)
        }}
      />
    )
  }
  render(
    <PronunciationProvider value={deps}>
      <Host />
    </PronunciationProvider>,
  )
  return { engine, changes }
}

describe('câu Đọc to từ (D-240)', () => {
  test('nằm trong bảng dạng làm được', () => {
    expect(isAnswerable('PRONOUNCE_WORD')).toBe(true)
    expect(rendererOf('PRONOUNCE_WORD').Component).toBe(PronounceWord)
    expect(pronounceAnswered(undefined)).toBe(false)
    expect(pronounceAnswered({ score: 80, phones: [] })).toBe(true)
  })

  test('đọc, chấm trên máy và gửi điểm cả từ cùng từng âm làm câu trả lời', async () => {
    const { engine, changes } = setup()
    expect(screen.getByText('cat')).toBeInTheDocument()
    expect(screen.getByText('/kæt/')).toBeInTheDocument() // D-241: IPA, không phải ARPAbet
    expect(engine.warmup).toHaveBeenCalled()
    await userEvent.click(screen.getByRole('button', { name: 'Bấm để đọc' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Dừng' }))
    await waitFor(() => expect(changes).toHaveLength(1))
    expect(engine.score).toHaveBeenCalledWith(expect.any(Float32Array), 'k æ t')
    expect(changes[0]).toEqual({
      score: 82,
      phones: [
        { phone: 'k', score: 95, heardAs: null },
        { phone: 'æ', score: 54, heardAs: 'ɛ' },
        { phone: 't', score: 98, heardAs: null },
      ],
    })
    expect(screen.getByLabelText('Điểm phát âm 82 trên 100')).toBeInTheDocument()
    expect(screen.getByText('nghe như ɛ')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Đọc lại' })).toBeInTheDocument()
  })

  test('âm nghe được ngoài bộ âm của mô hình (token đặc biệt) gửi heardAs null để máy chủ không từ chối cả câu', async () => {
    const odd: WordResult = { ...result, phones: [{ phone: 'k', gop: 0, score: 90, heardAs: 'SPN' }, ...result.phones.slice(1)] }
    const { changes } = setup({ engine: fakeEngine({ score: vi.fn(async () => odd) }) })
    await userEvent.click(screen.getByRole('button', { name: 'Bấm để đọc' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Dừng' }))
    await waitFor(() => expect(changes).toHaveLength(1))
    expect((changes[0] as { phones: { heardAs: string | null }[] }).phones.map((p) => p.heardAs)).toEqual([null, 'ɛ', null])
  })

  test('câu thiếu chuỗi âm thì không tải mô hình', () => {
    const { engine } = setup({ q: { ...question, payload: { word: 'cat' } } })
    expect(engine.warmup).not.toHaveBeenCalled()
  })

  test('chưa có mô hình thì báo như popup giải nghĩa, không đổi câu trả lời', async () => {
    const engine = fakeEngine({ warmup: vi.fn(async () => Promise.reject(new EngineError('model_unavailable'))), score: vi.fn(async () => Promise.reject(new EngineError('model_unavailable'))) })
    const { changes } = setup({ engine })
    await userEvent.click(screen.getByRole('button', { name: 'Bấm để đọc' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Chưa có mô hình chấm phát âm, thử lại sau')
    expect(changes).toHaveLength(0)
  })

  test('micro bị chặn thì báo cách bật', async () => {
    setup({ recorder: fakeRecorder(new RecorderError('mic_denied')) })
    await userEvent.click(screen.getByRole('button', { name: 'Bấm để đọc' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Bạn chưa cho phép dùng micro')
  })

  test('màn xem trước (disabled) không tải mô hình; trình duyệt thiếu micro thì báo', () => {
    const { engine } = setup({ disabled: true })
    expect(engine.warmup).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Bấm để đọc' })).toBeDisabled()
  })

  test('D-241: hiện phiên âm IPA chuẩn có dấu nhấn, vẫn chấm theo chuỗi âm của mô hình (D-242)', async () => {
    const { engine } = setup({ q: { ...question, payload: { word: 'computer', phones: 'k ə m p j uː ɾ ɚ', stressedPhones: 'K AH0 M P Y UW1 T ER0' } } })
    expect(screen.getByText('/kəmˈpjutɚ/')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Bấm để đọc' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Dừng' }))
    await waitFor(() => expect(engine.score).toHaveBeenCalledWith(expect.any(Float32Array), 'k ə m p j uː ɾ ɚ'))
  })

  test('trình duyệt không thu âm được thì không có nút đọc', () => {
    const { engine } = setup({ supported: false })
    expect(screen.queryByRole('button', { name: 'Bấm để đọc' })).not.toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('chưa thu âm được')
    expect(engine.warmup).not.toHaveBeenCalled()
  })

  test('màn kết quả: bài làm là điểm và âm nghe nhầm, đáp án đúng là chuỗi âm chuẩn', () => {
    expect(describeAnswer(question, { score: 82, phones: [{ phone: 'æ', score: 54, heardAs: 'ɛ' }, { phone: 't', score: 98, heardAs: null }] })).toBe(
      '82/100 · nghe nhầm æ thành ɛ',
    )
    expect(describeAnswer(question, { score: 90, phones: [] })).toBe('90/100')
    expect(describeAnswer(question, { phones: 'k æ t' })).toBe('/kæt/')
    expect(describeAnswer(question, { phones: 'HH AH L OW', stressedPhones: 'HH AH0 L OW1' })).toBe('/həˈloʊ/')
  })
})
