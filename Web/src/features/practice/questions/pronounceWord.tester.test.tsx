import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { PronunciationProvider, type PronunciationDeps } from '../../pronunciation/context'
import type { PronunciationEngine } from '../../pronunciation/engine'
import { EngineError, type WordResult } from '../../pronunciation/protocol'
import type { Recorder, Recording } from '../../pronunciation/recorder'
import { describeAnswer } from '../describe'
import type { Answer, Question } from '../types'
import { PronounceWord } from './PronounceWord'

// Tester D-240: nhánh lỗi và vòng đời của câu Đọc to từ ngoài pronounceWord.test.tsx.

const question: Question = { id: 9, type: 'PRONOUNCE_WORD', prompt: 'Đọc to từ sau.', payload: { word: 'cat', phones: 'k æ t' } }
const result: WordResult = {
  wordScore: 90,
  deviation: 0,
  phones: [
    { phone: 'k', gop: 0, score: 90, heardAs: null },
    { phone: 'æ', gop: 0, score: 90, heardAs: null },
    { phone: 't', gop: 0, score: 90, heardAs: null },
  ],
}

type Engine = PronunciationEngine & { warmup: ReturnType<typeof vi.fn>; score: ReturnType<typeof vi.fn> }

const engineOf = (over: Partial<PronunciationEngine> = {}): Engine =>
  ({ warmup: vi.fn(async () => {}), score: vi.fn(async () => result), ...over }) as Engine

/** Máy thu giả giữ lại lượt thu để test dừng, hủy. */
function recorderOf() {
  const recordings: (Recording & { cancel: ReturnType<typeof vi.fn> })[] = []
  const recorder: Recorder = {
    start: vi.fn(async () => {
      let finish: (a: Float32Array) => void = () => {}
      const rec = { result: new Promise<Float32Array>((res) => (finish = res)), stop: vi.fn(() => finish(new Float32Array(16000))), cancel: vi.fn() }
      recordings.push(rec)
      return rec
    }),
  }
  return { recorder, recordings }
}

function setup(opts: { engine?: Engine; q?: Question; value?: Answer } = {}) {
  const engine = opts.engine ?? engineOf()
  const { recorder, recordings } = recorderOf()
  const changes: (Answer | undefined)[] = []
  const deps: PronunciationDeps = { supported: () => true, engine: () => engine, recorder: () => recorder }
  function Host() {
    const [value, setValue] = useState<Answer | undefined>(opts.value)
    return (
      <PronounceWord
        question={opts.q ?? question}
        value={value}
        onChange={(v) => {
          changes.push(v)
          setValue(v)
        }}
      />
    )
  }
  const view = render(
    <PronunciationProvider value={deps}>
      <Host />
    </PronunciationProvider>,
  )
  return { engine, changes, recordings, view }
}

async function readOnce() {
  await userEvent.click(screen.getByRole('button', { name: /Bấm để đọc|Đọc lại/ }))
  await userEvent.click(await screen.findByRole('button', { name: 'Dừng' }))
}

afterEach(() => {
  Object.defineProperty(navigator, 'connection', { value: undefined, configurable: true })
})

describe('câu Đọc to từ: nhánh lỗi và vòng đời (tester D-240)', () => {
  test('làm nóng lỗi lúc hiện câu thì bấm đọc tải lại mô hình rồi chấm bình thường', async () => {
    const engine = engineOf({ warmup: vi.fn().mockRejectedValueOnce(new EngineError('model_unavailable')).mockResolvedValue(undefined) })
    const { changes } = setup({ engine })
    await waitFor(() => expect(engine.warmup).toHaveBeenCalledTimes(1))
    await readOnce()
    await waitFor(() => expect(changes).toHaveLength(1))
    expect(engine.warmup).toHaveBeenCalledTimes(2)
    expect(changes[0]).toMatchObject({ score: 90 })
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  test('ghi quá ngắn thì báo đọc lại, giữ câu trả lời cũ', async () => {
    const engine = engineOf({ score: vi.fn(async () => Promise.reject(new EngineError('too_short'))) })
    const old = { score: 85, phones: [{ phone: 'k', score: 85, heardAs: null }] }
    const { changes } = setup({ engine, value: old })
    expect(screen.getByLabelText('Điểm phát âm 85 trên 100')).toBeInTheDocument()
    await readOnce()
    expect(await screen.findByRole('alert')).toHaveTextContent('Chưa nghe rõ, đọc lại nhé')
    expect(changes).toHaveLength(0)
    expect(screen.getByLabelText('Điểm phát âm 85 trên 100')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Đọc lại' })).toBeEnabled()
  })

  test('câu thiếu chuỗi âm thì không có nút đọc và báo chưa chấm được', () => {
    setup({ q: { ...question, payload: { word: 'cat' } } })
    expect(screen.queryByRole('button', { name: 'Bấm để đọc' })).not.toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('Từ này chưa chấm phát âm được.')
    expect(screen.getByText('cat')).toBeInTheDocument()
  })

  // D-242: mặc định chấm trên máy chủ, không có mô hình nào để tải, nên chế độ tiết kiệm dữ liệu không chặn bước chuẩn bị
  test('chế độ tiết kiệm dữ liệu vẫn chấm được', async () => {
    Object.defineProperty(navigator, 'connection', { value: { saveData: true }, configurable: true })
    const { engine, changes } = setup()
    expect(engine.warmup).toHaveBeenCalled()
    await readOnce()
    await waitFor(() => expect(changes).toHaveLength(1))
    expect(engine.score).toHaveBeenCalledWith(expect.any(Float32Array), 'k æ t')
  })

  test('chuyển câu khi đang thu thì tắt micro và không ghi câu trả lời', async () => {
    const { recordings, changes, view } = setup()
    await userEvent.click(screen.getByRole('button', { name: 'Bấm để đọc' }))
    await screen.findByRole('button', { name: 'Dừng' })
    view.unmount()
    await waitFor(() => expect(recordings[0].cancel).toHaveBeenCalled())
    expect(changes).toHaveLength(0)
  })

  test('điểm máy trả về lẻ hoặc vượt khoảng được làm tròn và kẹp 0..100 trước khi gửi', async () => {
    const odd: WordResult = {
      wordScore: 100.4,
      deviation: 0,
      phones: [
        { phone: 'k', gop: 0, score: 100.6, heardAs: null },
        { phone: 'æ', gop: 0, score: -3, heardAs: 'ɛ' },
        { phone: 't', gop: 0, score: 49.5, heardAs: null },
      ],
    }
    const { changes } = setup({ engine: engineOf({ score: vi.fn(async () => odd) }) })
    await readOnce()
    await waitFor(() => expect(changes).toHaveLength(1))
    expect(changes[0]).toEqual({
      score: 100,
      phones: [
        { phone: 'k', score: 100, heardAs: null },
        { phone: 'æ', score: 0, heardAs: 'ɛ' },
        { phone: 't', score: 50, heardAs: null },
      ],
    })
  })

  test('màn kết quả chịu được câu trả lời sai định dạng', () => {
    expect(describeAnswer(question, { score: 'x' })).toBeNull()
    expect(describeAnswer(question, { score: 90, phones: { K: 1 } })).toBe('90/100')
    // phần tử null trong phones không làm màn kết quả lỗi
    expect(describeAnswer(question, { score: 70, phones: [null, { phone: 't', heardAs: 5 }] })).toBe('70/100')
    expect(describeAnswer(question, null)).toBeNull()
  })
})
