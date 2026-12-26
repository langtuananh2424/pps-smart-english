import { json } from '../../testUtils'
import { EngineError } from './protocol'
import { encodeWav, ServerPronunciationEngine } from './serverEngine'

// D-242: chấm trên máy chủ. Gửi WAV đã cắt lặng kèm chuỗi âm, nhận kết quả cùng dạng Web Worker; lỗi máy chủ đổi sang mã lỗi màn hình.

/** 0,5 giây lặng, 0,5 giây sóng sin, 0,5 giây lặng ở 16 kHz. */
const speech = () => {
  const x = new Float32Array(24000)
  for (let i = 8000; i < 16000; i++) x[i] = 0.5 * Math.sin(i / 5)
  return x
}

const err = (status: number, code: string) => new Response(JSON.stringify({ error: { code, message: code } }), { status })

function stubFetch(respond: () => Response) {
  const calls: { url: string; init?: RequestInit }[] = []
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    calls.push({ url, init })
    return respond()
  })
  return calls
}

afterEach(() => vi.unstubAllGlobals())

// Blob của jsdom chưa có arrayBuffer(): đọc bằng FileReader.
const readBlob = (b: Blob) =>
  new Promise<ArrayBuffer>((resolve, reject) => {
    const r = new FileReader()
    r.onload = () => resolve(r.result as ArrayBuffer)
    r.onerror = () => reject(r.error)
    r.readAsArrayBuffer(b)
  })

describe('encodeWav', () => {
  test('header PCM 16-bit một kênh và mẫu bị kẹp trong [-1, 1]', async () => {
    const blob = encodeWav(new Float32Array([0, 1, -1, 2]), 16000)
    const v = new DataView(await readBlob(blob))
    const tag = (at: number) => String.fromCharCode(...[0, 1, 2, 3].map((i) => v.getUint8(at + i)))
    expect([tag(0), tag(8), tag(12), tag(36)]).toEqual(['RIFF', 'WAVE', 'fmt ', 'data'])
    expect(v.getUint16(20, true)).toBe(1)
    expect(v.getUint16(22, true)).toBe(1)
    expect(v.getUint32(24, true)).toBe(16000)
    expect(v.getUint32(40, true)).toBe(8)
    expect([v.getInt16(44, true), v.getInt16(46, true), v.getInt16(48, true), v.getInt16(50, true)]).toEqual([0, 32767, -32768, 32767])
  })
})

describe('ServerPronunciationEngine', () => {
  test('làm nóng không tải gì; chấm gửi đoạn đã cắt lặng và chuỗi âm', async () => {
    const calls = stubFetch(() =>
      json(200, { wordScore: 80, deviation: 0.1, engineMs: 300, totalMs: 320, phones: [{ phone: 'k', gop: -0.2, score: 82, heardAs: null }] }),
    )
    const engine = new ServerPronunciationEngine()
    await engine.warmup()
    expect(calls).toHaveLength(0)
    const r = await engine.score(speech(), 'k')
    expect(r).toEqual({ wordScore: 80, deviation: 0.1, phones: [{ phone: 'k', gop: -0.2, score: 82, heardAs: null }] })
    expect(calls[0].url).toBe('/api/me/pronunciation/score')
    expect(calls[0].init?.method).toBe('POST')
    const form = calls[0].init?.body as FormData
    expect(form.get('phones')).toBe('k')
    const audio = form.get('audio') as Blob
    // 0,5 giây tiếng + đệm 2 × 80 ms, không gửi phần lặng hai đầu
    expect(audio.size).toBeLessThan(44 + 2 * 16000 * 0.7)
    expect(audio.size).toBeGreaterThan(44 + 2 * 16000 * 0.4)
  })

  test('im lặng thì báo đọc lại, không gọi máy chủ', async () => {
    const calls = stubFetch(() => json(200, {}))
    await expect(new ServerPronunciationEngine().score(new Float32Array(16000), 'k')).rejects.toMatchObject({ code: 'too_short' })
    expect(calls).toHaveLength(0)
  })

  test.each([
    [422, 'too_short', 'too_short'],
    [400, 'unknown_phone', 'unknown_phone'],
    [503, 'model_unavailable', 'model_unavailable'],
    [429, 'rate_limited', 'failed'],
    [500, 'INTERNAL', 'failed'],
  ])('máy chủ trả %i %s thì báo %s', async (status, code, expected) => {
    stubFetch(() => err(status, code))
    const e = await new ServerPronunciationEngine().score(speech(), 'k').catch((x: unknown) => x)
    expect(e).toBeInstanceOf(EngineError)
    expect((e as EngineError).code).toBe(expected)
  })
})
