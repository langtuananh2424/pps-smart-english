import { resample, toMono } from './audio'
import { PRONUNCIATION } from './config'

// FR-AI-05: thu giọng một từ bằng micro, tự dừng ở độ dài tối đa, trả âm thanh 16 kHz một kênh.

export type RecorderErrorCode = 'mic_denied' | 'mic_unavailable' | 'cancelled' | 'failed'

export class RecorderError extends Error {
  constructor(readonly code: RecorderErrorCode) {
    super(code)
    this.name = 'RecorderError'
  }
}

export interface Recording {
  /** Dừng sớm; result vẫn trả phần đã thu. */
  stop(): void
  /** Bỏ lượt thu (đóng popup): tắt micro, result ném RecorderError('cancelled'). */
  cancel(): void
  readonly result: Promise<Float32Array>
}

export interface Recorder {
  /** Xin quyền micro và bắt đầu thu; tự dừng sau maxMs. */
  start(maxMs: number): Promise<Recording>
}

export type AudioDecoder = (blob: Blob) => Promise<Float32Array>

// Trình duyệt tự giải mã và đổi về 16 kHz khi decode bằng OfflineAudioContext 16 kHz; không có thì đổi bằng tay.
export const decodeTo16kMono: AudioDecoder = async (blob) => {
  const rate = PRONUNCIATION.sampleRate
  const bytes = await blob.arrayBuffer()
  let buffer: AudioBuffer
  if (typeof OfflineAudioContext !== 'undefined') {
    buffer = await new OfflineAudioContext(1, rate, rate).decodeAudioData(bytes)
  } else {
    const ctx = new AudioContext()
    try {
      buffer = await ctx.decodeAudioData(bytes)
    } finally {
      void ctx.close()
    }
  }
  const channels = Array.from({ length: buffer.numberOfChannels }, (_, i) => buffer.getChannelData(i))
  // Sao chép: mảng có thể là bộ nhớ của AudioBuffer, còn engine sẽ chuyển quyền sở hữu bộ đệm sang worker.
  return resample(toMono(channels), buffer.sampleRate, rate).slice()
}

const micError = (e: unknown) => {
  const name = e instanceof DOMException || e instanceof Error ? e.name : ''
  if (name === 'NotAllowedError' || name === 'SecurityError') return new RecorderError('mic_denied')
  if (name === 'NotFoundError' || name === 'NotReadableError' || name === 'OverconstrainedError') return new RecorderError('mic_unavailable')
  return new RecorderError('failed')
}

export class MediaRecorderRecorder implements Recorder {
  constructor(private readonly decode: AudioDecoder = decodeTo16kMono) {}

  async start(maxMs: number): Promise<Recording> {
    let stream: MediaStream
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true })
    } catch (e) {
      throw micError(e)
    }
    // Luôn tắt micro sau khi xong để trình duyệt thôi hiện biểu tượng đang thu.
    const release = () => stream.getTracks().forEach((t) => t.stop())
    let rec: MediaRecorder
    try {
      rec = new MediaRecorder(stream)
    } catch {
      release()
      throw new RecorderError('failed')
    }
    const chunks: Blob[] = []
    let cancelled = false
    let timer: ReturnType<typeof setTimeout> | undefined
    const result = new Promise<Float32Array>((resolve, reject) => {
      rec.ondataavailable = (e) => {
        if (e.data.size > 0) chunks.push(e.data)
      }
      rec.onstop = () => {
        clearTimeout(timer)
        release()
        if (cancelled) return reject(new RecorderError('cancelled'))
        this.decode(new Blob(chunks, { type: rec.mimeType || chunks[0]?.type || '' })).then(resolve, () => reject(new RecorderError('failed')))
      }
      rec.onerror = () => {
        clearTimeout(timer)
        release()
        reject(new RecorderError('failed'))
      }
    })
    result.catch(() => {}) // lượt bị hủy không ai chờ kết quả; tránh lỗi "unhandled rejection"
    const stop = () => {
      if (rec.state !== 'inactive') rec.stop()
    }
    try {
      rec.start()
    } catch {
      release()
      throw new RecorderError('failed')
    }
    timer = setTimeout(stop, maxMs)
    return {
      stop,
      cancel: () => {
        cancelled = true
        stop()
      },
      result,
    }
  }
}

/** Trình duyệt có đủ micro, MediaRecorder, giải mã âm thanh, Web Worker và WebAssembly thì mới hiện nút luyện. */
/** Thu âm và giải mã được về 16 kHz (đủ để chấm trên máy chủ, D-242). */
export function isRecordingSupported(): boolean {
  return (
    typeof navigator !== 'undefined' &&
    typeof navigator.mediaDevices?.getUserMedia === 'function' &&
    typeof MediaRecorder !== 'undefined' &&
    (typeof OfflineAudioContext !== 'undefined' || typeof AudioContext !== 'undefined')
  )
}

/** Như trên, thêm Web Worker và WebAssembly để chạy mô hình trên máy (D-239). */
export function isPracticeSupported(): boolean {
  return isRecordingSupported() && typeof Worker !== 'undefined' && typeof WebAssembly === 'object'
}
