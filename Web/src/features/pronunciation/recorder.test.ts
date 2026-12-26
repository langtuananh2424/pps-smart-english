import { isPracticeSupported, MediaRecorderRecorder, RecorderError } from './recorder'

class FakeMediaRecorder {
  static last: FakeMediaRecorder
  state: 'inactive' | 'recording' = 'inactive'
  mimeType = 'audio/webm'
  ondataavailable: ((e: { data: Blob }) => void) | null = null
  onstop: (() => void) | null = null
  onerror: (() => void) | null = null
  constructor(readonly stream: unknown) {
    FakeMediaRecorder.last = this
  }
  start() {
    this.state = 'recording'
  }
  stop() {
    this.state = 'inactive'
    this.ondataavailable?.({ data: new Blob(['x'], { type: 'audio/webm' }) })
    this.onstop?.()
  }
}

function setupMic(getUserMedia: () => Promise<unknown>) {
  Object.defineProperty(navigator, 'mediaDevices', { value: { getUserMedia }, configurable: true })
  vi.stubGlobal('MediaRecorder', FakeMediaRecorder)
}
const stream = () => {
  const track = { stop: vi.fn() }
  return { track, stream: { getTracks: () => [track] } }
}

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  delete (navigator as { mediaDevices?: unknown }).mediaDevices
})

describe('MediaRecorderRecorder', () => {
  test('tự dừng ở độ dài tối đa, giải mã và tắt micro', async () => {
    vi.useFakeTimers()
    const s = stream()
    setupMic(async () => s.stream)
    const pcm = new Float32Array(16000)
    const decode = vi.fn(async () => pcm)
    const rec = await new MediaRecorderRecorder(decode).start(3000)
    expect(FakeMediaRecorder.last.state).toBe('recording')
    vi.advanceTimersByTime(2999)
    expect(FakeMediaRecorder.last.state).toBe('recording')
    vi.advanceTimersByTime(1)
    await expect(rec.result).resolves.toBe(pcm)
    expect(decode).toHaveBeenCalledTimes(1)
    expect(s.track.stop).toHaveBeenCalled()
  })

  test('dừng sớm trả phần đã thu', async () => {
    const s = stream()
    setupMic(async () => s.stream)
    const rec = await new MediaRecorderRecorder(async () => new Float32Array(3)).start(3000)
    rec.stop()
    expect((await rec.result).length).toBe(3)
    expect(s.track.stop).toHaveBeenCalled()
  })

  test('hủy lượt thu: tắt micro, kết quả ném cancelled', async () => {
    const s = stream()
    setupMic(async () => s.stream)
    const decode = vi.fn(async () => new Float32Array(1))
    const rec = await new MediaRecorderRecorder(decode).start(3000)
    rec.cancel()
    await expect(rec.result).rejects.toMatchObject({ code: 'cancelled' })
    expect(decode).not.toHaveBeenCalled()
    expect(s.track.stop).toHaveBeenCalled()
  })

  test('từ chối quyền micro → mic_denied; không có micro → mic_unavailable', async () => {
    setupMic(async () => {
      throw new DOMException('denied', 'NotAllowedError')
    })
    await expect(new MediaRecorderRecorder().start(3000)).rejects.toMatchObject({ code: 'mic_denied' })
    setupMic(async () => {
      throw new DOMException('none', 'NotFoundError')
    })
    const err = await new MediaRecorderRecorder().start(3000).catch((e: unknown) => e)
    expect(err).toBeInstanceOf(RecorderError)
    expect((err as RecorderError).code).toBe('mic_unavailable')
  })

  test('giải mã lỗi → failed', async () => {
    const s = stream()
    setupMic(async () => s.stream)
    const rec = await new MediaRecorderRecorder(async () => {
      throw new Error('bad')
    }).start(3000)
    rec.stop()
    await expect(rec.result).rejects.toMatchObject({ code: 'failed' })
  })
})

describe('isPracticeSupported', () => {
  test('jsdom thiếu micro và Worker nên không hỗ trợ', () => {
    expect(isPracticeSupported()).toBe(false)
  })

  test('đủ micro, MediaRecorder, giải mã, Worker, WebAssembly thì hỗ trợ', () => {
    setupMic(async () => ({}))
    vi.stubGlobal('Worker', class {})
    vi.stubGlobal('OfflineAudioContext', class {})
    expect(isPracticeSupported()).toBe(true)
  })
})
