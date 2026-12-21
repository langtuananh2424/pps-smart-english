import { WorkerPronunciationEngine } from './engine'
import type { WorkerRequest, WorkerResponse } from './protocol'

class FakeWorker {
  onmessage: ((e: { data: WorkerResponse }) => void) | null = null
  onerror: (() => void) | null = null
  sent: { msg: WorkerRequest; transfer: Transferable[] }[] = []
  terminate = vi.fn()
  postMessage(msg: WorkerRequest, transfer: Transferable[]) {
    this.sent.push({ msg, transfer })
  }
  reply(m: WorkerResponse) {
    this.onmessage?.({ data: m })
  }
}

function setup() {
  const workers: FakeWorker[] = []
  const engine = new WorkerPronunciationEngine(() => {
    const w = new FakeWorker()
    workers.push(w)
    return w as unknown as Worker
  })
  return { engine, workers }
}

const result = { wordScore: 90, deviation: 0, phones: [{ phone: 'K', gop: 0, score: 100, heardAs: null }] }

describe('WorkerPronunciationEngine', () => {
  test('warmup gửi một lần, chờ ready; score chuyển bộ đệm âm thanh và nhận kết quả theo id', async () => {
    const { engine, workers } = setup()
    const warm = engine.warmup()
    engine.warmup()
    expect(workers).toHaveLength(1)
    expect(workers[0].sent).toEqual([{ msg: { type: 'warmup' }, transfer: [] }])
    workers[0].reply({ type: 'ready' })
    await expect(warm).resolves.toBeUndefined()

    const audio = new Float32Array(10)
    const buffer = audio.buffer
    const scored = engine.score(audio, 'K')
    await vi.waitFor(() => expect(workers[0].sent).toHaveLength(2))
    const { msg, transfer } = workers[0].sent[1]
    expect(msg).toMatchObject({ type: 'score', phones: 'K' })
    expect(transfer).toEqual([buffer])
    workers[0].reply({ type: 'result', id: (msg as { id: number }).id, result })
    await expect(scored).resolves.toEqual(result)
  })

  test('lỗi chấm trả EngineError đúng mã', async () => {
    const { engine, workers } = setup()
    void engine.warmup()
    workers[0].reply({ type: 'ready' })
    const scored = engine.score(new Float32Array(1), 'K')
    await vi.waitFor(() => expect(workers[0].sent).toHaveLength(2))
    const id = (workers[0].sent[1].msg as { id: number }).id
    workers[0].reply({ type: 'error', id, code: 'too_short' })
    await expect(scored).rejects.toMatchObject({ name: 'EngineError', code: 'too_short' })
  })

  test('làm nóng lỗi thì lần gọi sau gửi lại', async () => {
    const { engine, workers } = setup()
    const first = engine.warmup()
    workers[0].reply({ type: 'error', code: 'model_unavailable' })
    await expect(first).rejects.toMatchObject({ code: 'model_unavailable' })
    await Promise.resolve()
    void engine.warmup().catch(() => undefined)
    expect(workers[0].sent).toHaveLength(2)
  })

  test('worker hỏng (không tải được mã): mọi lượt chờ nhận model_unavailable, lần sau tạo worker mới', async () => {
    const { engine, workers } = setup()
    const warm = engine.warmup()
    workers[0].onerror?.()
    await expect(warm).rejects.toMatchObject({ code: 'model_unavailable' })
    expect(workers[0].terminate).toHaveBeenCalled()
    await Promise.resolve()
    void engine.warmup().catch(() => undefined)
    expect(workers).toHaveLength(2)
  })

  test('không tạo được worker → model_unavailable', async () => {
    const engine = new WorkerPronunciationEngine(() => {
      throw new Error('no worker')
    })
    await expect(engine.warmup()).rejects.toMatchObject({ code: 'model_unavailable' })
  })
})
