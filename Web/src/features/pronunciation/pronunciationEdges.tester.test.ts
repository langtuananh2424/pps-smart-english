import { capLength, normalize, prepareForModel, resample, toMono, trimSilence } from './audio'
import { WorkerPronunciationEngine } from './engine'
import { minFrames, scoreWord } from './gop'
import type { WorkerRequest, WorkerResponse } from './protocol'
import { createScorer, type AcousticModel } from './scorer'
import { parseVocab, UnknownPhoneError } from './vocab'

// Tester đợt FR-AI-05 (PR 199): biên của GOP, xử lý âm thanh, lõi chấm và engine Web Worker mà test sẵn có chưa phủ.

// Hàng logits một khung: token v rất chắc, các token khác rất thấp.
const sure = (V: number, v: number) => Array.from({ length: V }, (_, x) => (x === v ? 10 : -10))

describe('gop: biên', () => {
  test('ít khung hơn số âm, đích rỗng, logits thiếu hoặc NaN → null (không chấm bừa)', () => {
    expect(scoreWord({ logits: sure(3, 1), T: 1, V: 3, blankId: 0, target: [1, 2] })).toBeNull()
    expect(scoreWord({ logits: sure(3, 0), T: 1, V: 3, blankId: 0, target: [] })).toBeNull()
    expect(scoreWord({ logits: [0, 0, 0], T: 2, V: 3, blankId: 0, target: [1] })).toBeNull()
    expect(scoreWord({ logits: [Number.NaN, 0, 0], T: 1, V: 3, blankId: 0, target: [1] })).toBeNull()
  })

  test('âm lặp liền nhau: 2 khung không đủ, 3 khung (âm, blank, âm) thì chấm được', () => {
    expect(minFrames([1, 1])).toBe(3)
    expect(scoreWord({ logits: [...sure(3, 1), ...sure(3, 1)], T: 2, V: 3, blankId: 0, target: [1, 1] })).toBeNull()
    const r = scoreWord({ logits: [...sure(3, 1), ...sure(3, 0), ...sure(3, 1)], T: 3, V: 3, blankId: 0, target: [1, 1] })!
    expect(r.phones).toHaveLength(2)
    expect(r.wordScore).toBe(100)
  })

  test('một âm một khung: điểm 0–100, gop ≤ 0', () => {
    const r = scoreWord({ logits: [0.1, 0.4, 0.3], T: 1, V: 3, blankId: 0, target: [2] })!
    expect(r.phones).toHaveLength(1)
    expect(r.phones[0].gop).toBeLessThanOrEqual(0)
    expect(r.wordScore).toBeGreaterThanOrEqual(0)
    expect(r.wordScore).toBeLessThanOrEqual(100)
    expect(r.phones[0].heardAs).toBe(1)
  })

  test('đọc hẳn từ khác (mọi khung chắc một âm ngoài đích) → điểm thấp, "nghe như" chỉ ra âm đó', () => {
    const rows = Array.from({ length: 6 }, () => sure(5, 4)).flat()
    const r = scoreWord({ logits: rows, T: 6, V: 5, blankId: 0, target: [1, 2, 3] })!
    expect(r.wordScore).toBeLessThan(10)
    expect(r.phones.every((p) => p.heardAs === 4)).toBe(true)
  })
})

describe('audio: biên', () => {
  test('mảng rỗng đi qua mọi bước mà không lỗi', () => {
    const empty = new Float32Array(0)
    expect(trimSilence(empty, 16000).length).toBe(0)
    expect(normalize(empty).length).toBe(0)
    expect(capLength(empty, 16000, 3000).length).toBe(0)
    expect(resample(empty, 48000, 16000).length).toBe(0)
    expect(prepareForModel(empty, 16000, 3000).length).toBe(0)
  })

  test('im lặng hoàn toàn → rỗng (coi như chưa nói); tín hiệu hằng (DC) chuẩn hóa ra 0, không NaN/Infinity', () => {
    expect(prepareForModel(new Float32Array(16000), 16000, 3000).length).toBe(0)
    const dc = normalize(new Float32Array(1600).fill(0.5))
    expect(dc.every((x) => x === 0)).toBe(true)
  })

  test('ghi rất dài bị cắt đúng độ dài tối đa, kết quả hữu hạn, trung bình ~0', () => {
    const long = Float32Array.from({ length: 16000 * 10 }, (_, i) => 0.4 * Math.sin(i / 5))
    const out = prepareForModel(long, 16000, 3000)
    expect(out.length).toBe(48000)
    expect(out.every(Number.isFinite)).toBe(true)
    expect(Math.abs(out.reduce((a, x) => a + x, 0) / out.length)).toBeLessThan(1e-3)
  })

  test('một mẫu duy nhất và kênh lệch độ dài', () => {
    expect(Array.from(resample(Float32Array.from([1]), 8000, 16000))).toEqual([1, 1])
    expect(resample(Float32Array.from([1, 2, 3]), 48000, 16000).length).toBe(1)
    expect(Array.from(toMono([Float32Array.from([1, 1, 1]), Float32Array.from([3])]))).toEqual([2])
  })
})

describe('vocab: token đặc biệt không bao giờ là âm đích', () => {
  const vocab = parseVocab({ '[PAD]': 0, '<s>': 1, '|': 2, K: 3, '[UNK]': 4 })
  test.each(['[PAD]', '<s>', '|', '[UNK]', '', '   '])('"%s" → UnknownPhoneError', (phones) => {
    expect(() => vocab.idsOf(phones)).toThrow(UnknownPhoneError)
  })
  test('chữ thường và khoảng trắng thừa vẫn khớp', () => {
    expect(vocab.idsOf('  k   K ')).toEqual([3, 3])
  })
})

describe('createScorer: không nghe thấy âm nào', () => {
  const vocab = parseVocab({ '[PAD]': 0, K: 1, AE: 2, T: 3, EH: 4, '[UNK]': 5 })
  const V = vocab.size
  const speech = () => Float32Array.from({ length: 8000 }, (_, i) => 0.3 * Math.sin(i / 3))

  /**
   * Mô hình chắc chắn mọi khung là blank (tiếng ồn, ho, thở vào micro: đủ to để qua bước cắt lặng nhưng không có âm nào).
   * GOP chỉ so âm đích với âm không-blank mạnh nhất nên ra 100 điểm dù học viên chưa đọc gì. system-design 5.9 bước 5 có
   * độ lệch đường tự do/đường ép (deviation) để bắt trường hợp này, nhưng điểm và màn hình không dùng đến.
   */
  test('mọi khung là blank thì không được điểm cao: báo "chưa nghe rõ" hoặc điểm thấp', async () => {
    const T = 6
    const data = new Float32Array(T * V)
    for (let t = 0; t < T; t++) data[t * V] = 10
    const model: AcousticModel = { run: async () => ({ data, dims: [1, T, V] }) }
    const scorer = createScorer({ loadModel: async () => model, loadVocab: async () => vocab })
    const outcome = await scorer.score(speech(), 'K AE T').then(
      (r) => ({ ok: true as const, wordScore: r.wordScore }),
      (e: unknown) => ({ ok: false as const, error: e }),
    )
    if (outcome.ok) expect(outcome.wordScore).toBeLessThan(50)
    else expect(outcome.error).toMatchObject({ code: 'too_short' })
  })

  test('mô hình trả dims sai hoặc V nhỏ hơn vocab → failed, không ném lỗi lạ', async () => {
    const bad: AcousticModel = { run: async () => ({ data: new Float32Array(6), dims: [1, 3, 2] }) }
    const scorer = createScorer({ loadModel: async () => bad, loadVocab: async () => vocab })
    await expect(scorer.score(speech(), 'K AE T')).rejects.toMatchObject({ code: 'failed' })
  })

  test('mô hình lỗi giữa lượt chấm → failed; lượt sau vẫn chạy (hàng đợi không kẹt)', async () => {
    const good = new Float32Array(3 * V)
    good[1] = 10
    good[V + 2] = 10
    good[2 * V + 3] = 10
    let calls = 0
    const model: AcousticModel = {
      run: async (audio) => {
        calls++
        if (calls === 2 && audio.length !== 16000) throw new Error('wasm OOM')
        return { data: good, dims: [1, 3, V] }
      },
    }
    const scorer = createScorer({ loadModel: async () => model, loadVocab: async () => vocab })
    const first = scorer.score(speech(), 'K AE T')
    const second = scorer.score(speech(), 'K AE T')
    await expect(first).rejects.toMatchObject({ code: 'failed' })
    await expect(second).resolves.toMatchObject({ wordScore: 100 })
  })
})

class FakeWorker {
  onmessage: ((e: { data: WorkerResponse }) => void) | null = null
  onerror: (() => void) | null = null
  sent: WorkerRequest[] = []
  terminate = vi.fn()
  postMessage(msg: WorkerRequest) {
    this.sent.push(msg)
  }
  reply(m: WorkerResponse) {
    this.onmessage?.({ data: m })
  }
}

describe('WorkerPronunciationEngine: worker chết giữa chừng', () => {
  function setup() {
    const workers: FakeWorker[] = []
    const engine = new WorkerPronunciationEngine(() => {
      const w = new FakeWorker()
      workers.push(w)
      return w as unknown as Worker
    })
    return { engine, workers }
  }
  const scoreId = (w: FakeWorker) => (w.sent.find((m) => m.type === 'score') as { id: number }).id
  const result = { wordScore: 77, deviation: 0, phones: [] }

  test('worker hỏng khi đang chấm: lượt chờ nhận model_unavailable, worker cũ bị tắt, lượt sau tạo worker mới và chấm được', async () => {
    const { engine, workers } = setup()
    const warm = engine.warmup()
    workers[0].reply({ type: 'ready' })
    await warm

    const pending = engine.score(new Float32Array(4), 'K')
    await vi.waitFor(() => expect(workers[0].sent.some((m) => m.type === 'score')).toBe(true))
    workers[0].onerror?.()
    await expect(pending).rejects.toMatchObject({ name: 'EngineError', code: 'model_unavailable' })
    expect(workers[0].terminate).toHaveBeenCalled()

    const next = engine.score(new Float32Array(4), 'K')
    await vi.waitFor(() => expect(workers).toHaveLength(2))
    await vi.waitFor(() => expect(workers[1].sent.some((m) => m.type === 'score')).toBe(true))
    workers[1].reply({ type: 'result', id: scoreId(workers[1]), result })
    await expect(next).resolves.toEqual(result)
  })

  test('phản hồi lạ id (của lượt đã hủy) không làm xong lượt khác', async () => {
    const { engine, workers } = setup()
    void engine.warmup()
    workers[0].reply({ type: 'ready' })
    let settled = false
    const pending = engine.score(new Float32Array(1), 'K').finally(() => (settled = true))
    await vi.waitFor(() => expect(workers[0].sent.some((m) => m.type === 'score')).toBe(true))
    const id = scoreId(workers[0])
    workers[0].reply({ type: 'result', id: id + 100, result })
    workers[0].reply({ type: 'error', id: id + 101, code: 'failed' })
    await Promise.resolve()
    expect(settled).toBe(false)
    workers[0].reply({ type: 'result', id, result })
    await expect(pending).resolves.toEqual(result)
  })
})
