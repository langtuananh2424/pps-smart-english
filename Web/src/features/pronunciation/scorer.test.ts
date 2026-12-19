import { EngineError, type WorkerResponse } from './protocol'
import { createScorer, handleWorkerMessage, type AcousticModel } from './scorer'
import { parseVocab } from './vocab'

const vocab = parseVocab({ '[PAD]': 0, K: 1, AE: 2, T: 3, EH: 4, '[UNK]': 5 })
const V = vocab.size

// Mỗi hàng là một khung: { id token: logit }, token khác bằng 0.
const logits = (rows: Record<number, number>[]) => {
  const data = new Float32Array(rows.length * V)
  rows.forEach((r, t) => Object.entries(r).forEach(([v, x]) => (data[t * V + Number(v)] = x)))
  return { data, dims: [1, rows.length, V] as const }
}
const speech = () => Float32Array.from({ length: 8000 }, (_, i) => 0.3 * Math.sin(i / 3))

function fakeModel(rows: Record<number, number>[]) {
  const run = vi.fn(async (audio: Float32Array) => (audio.length === 16000 && audio.every((x) => x === 0) ? logits([{ 0: 1 }]) : logits(rows)))
  const model: AcousticModel = { run }
  return { model, run }
}

describe('createScorer', () => {
  test('làm nóng tải vocab, mô hình và chạy thử một lượt', async () => {
    const { model, run } = fakeModel([])
    const loadModel = vi.fn(async () => model)
    const s = createScorer({ loadModel, loadVocab: async () => vocab })
    await s.warmup()
    await s.warmup()
    expect(loadModel).toHaveBeenCalledTimes(1)
    expect(run).toHaveBeenCalledTimes(1)
  })

  test('đọc đúng: điểm cao, tên âm lấy từ vocab', async () => {
    const { model } = fakeModel([{ 1: 10 }, { 2: 10 }, { 3: 10 }])
    const r = await createScorer({ loadModel: async () => model, loadVocab: async () => vocab }).score(speech(), 'K AE T')
    expect(r.wordScore).toBe(100)
    expect(r.phones.map((p) => [p.phone, p.score, p.heardAs])).toEqual([
      ['K', 100, null],
      ['AE', 100, null],
      ['T', 100, null],
    ])
  })

  test('đọc nhầm âm: điểm âm thấp và "nghe như" âm khác; token đặc biệt không hiện', async () => {
    const { model } = fakeModel([{ 1: 10 }, { 4: 10, 2: 2 }, { 5: 10, 3: 2 }])
    const r = await createScorer({ loadModel: async () => model, loadVocab: async () => vocab }).score(speech(), 'K AE T')
    expect(r.phones[1]).toMatchObject({ phone: 'AE', score: 0, heardAs: 'EH' })
    expect(r.phones[2]).toMatchObject({ phone: 'T', heardAs: null })
    expect(r.wordScore).toBeLessThan(50)
  })

  test('im lặng hoặc quá ít khung → too_short', async () => {
    const { model } = fakeModel([{ 1: 10 }, { 2: 10 }])
    const s = createScorer({ loadModel: async () => model, loadVocab: async () => vocab })
    await expect(s.score(new Float32Array(16000), 'K AE T')).rejects.toMatchObject({ code: 'too_short' })
    await expect(s.score(speech(), 'K AE T')).rejects.toMatchObject({ code: 'too_short' })
  })

  test('âm không có trong vocab → unknown_phone', async () => {
    const { model } = fakeModel([{ 1: 10 }])
    const s = createScorer({ loadModel: async () => model, loadVocab: async () => vocab })
    await expect(s.score(speech(), 'K ZZ')).rejects.toMatchObject({ code: 'unknown_phone' })
  })

  test('tải mô hình lỗi → model_unavailable, lần sau tải lại', async () => {
    const { model } = fakeModel([])
    const loadModel = vi.fn<() => Promise<AcousticModel>>().mockRejectedValueOnce(new Error('404')).mockResolvedValue(model)
    const s = createScorer({ loadModel, loadVocab: async () => vocab })
    await expect(s.warmup()).rejects.toBeInstanceOf(EngineError)
    await expect(s.warmup()).resolves.toBeUndefined()
    expect(loadModel).toHaveBeenCalledTimes(2)
  })
})

describe('handleWorkerMessage', () => {
  const posts = () => {
    const out: WorkerResponse[] = []
    return { out, post: (m: WorkerResponse) => out.push(m) }
  }

  test('warmup → ready; score → result cùng id', async () => {
    const { model } = fakeModel([{ 1: 10 }, { 2: 10 }, { 3: 10 }])
    const s = createScorer({ loadModel: async () => model, loadVocab: async () => vocab })
    const p = posts()
    await handleWorkerMessage(s, { type: 'warmup' }, p.post)
    await handleWorkerMessage(s, { type: 'score', id: 7, audio: speech(), phones: 'K AE T' }, p.post)
    expect(p.out[0]).toEqual({ type: 'ready' })
    expect(p.out[1]).toMatchObject({ type: 'result', id: 7, result: { wordScore: 100 } })
  })

  test('lỗi trả mã, có id nếu là lượt chấm', async () => {
    const s = createScorer({ loadModel: async () => Promise.reject(new Error('x')), loadVocab: async () => vocab })
    const p = posts()
    await handleWorkerMessage(s, { type: 'warmup' }, p.post)
    await handleWorkerMessage(s, { type: 'score', id: 3, audio: speech(), phones: 'K' }, p.post)
    expect(p.out).toEqual([
      { type: 'error', code: 'model_unavailable' },
      { type: 'error', id: 3, code: 'model_unavailable' },
    ])
  })
})
