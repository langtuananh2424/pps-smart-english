import { api, ApiError } from '../../lib/api'
import { capLength, trimSilence } from './audio'
import { PRONUNCIATION } from './config'
import type { PronunciationEngine } from './engine'
import { EngineError, type WordResult } from './protocol'

// FR-AI-05, D-242: chấm trên máy chủ bằng mô hình lv-60 của speaking engine. Không tải mô hình về máy học viên; mỗi lượt gửi
// đoạn đọc đã cắt lặng (WAV 16 kHz 16-bit một kênh, vài chục KB) kèm chuỗi âm đích, nhận kết quả cùng dạng với Web Worker.

/** Float32 [-1, 1] → WAV PCM 16-bit một kênh. */
export function encodeWav(samples: Float32Array, rate: number): Blob {
  const buf = new ArrayBuffer(44 + samples.length * 2)
  const v = new DataView(buf)
  const ascii = (at: number, s: string) => [...s].forEach((c, i) => v.setUint8(at + i, c.charCodeAt(0)))
  ascii(0, 'RIFF')
  v.setUint32(4, 36 + samples.length * 2, true)
  ascii(8, 'WAVE')
  ascii(12, 'fmt ')
  v.setUint32(16, 16, true) // độ dài chunk fmt
  v.setUint16(20, 1, true) // PCM
  v.setUint16(22, 1, true) // một kênh
  v.setUint32(24, rate, true)
  v.setUint32(28, rate * 2, true) // byte mỗi giây
  v.setUint16(32, 2, true) // byte mỗi mẫu
  v.setUint16(34, 16, true)
  ascii(36, 'data')
  v.setUint32(40, samples.length * 2, true)
  for (let i = 0; i < samples.length; i++) {
    const s = Math.max(-1, Math.min(1, samples[i]))
    v.setInt16(44 + i * 2, s < 0 ? s * 0x8000 : s * 0x7fff, true)
  }
  return new Blob([buf], { type: 'audio/wav' })
}

/** Mã lỗi máy chủ → mã lỗi màn hình đang dùng cho Web Worker. */
const codeOf = (e: unknown) => {
  if (!(e instanceof ApiError)) return 'failed' as const
  if (e.code === 'too_short') return 'too_short' as const
  if (e.code === 'unknown_phone') return 'unknown_phone' as const
  if (e.code === 'model_unavailable') return 'model_unavailable' as const
  return 'failed' as const
}

export class ServerPronunciationEngine implements PronunciationEngine {
  /** Không có gì để tải trước: mô hình nằm sẵn trên máy chủ. */
  warmup(): Promise<void> {
    return Promise.resolve()
  }

  async score(audio: Float32Array, phones: string): Promise<WordResult> {
    // Cắt lặng ngay trên máy để gửi ít dữ liệu hơn; chuẩn hóa biên độ là việc của bộ tiền xử lý của mô hình trên máy chủ.
    const rate = PRONUNCIATION.sampleRate
    const speech = capLength(trimSilence(audio, rate), rate, PRONUNCIATION.maxRecordMs)
    if (speech.length < (rate * PRONUNCIATION.minSpeechMs) / 1000) throw new EngineError('too_short')
    const form = new FormData()
    form.append('audio', encodeWav(speech, rate), 'word.wav')
    form.append('phones', phones)
    try {
      const r = await api<WordResult>(PRONUNCIATION.scoreUrl, { method: 'POST', body: form })
      return { wordScore: r.wordScore, deviation: r.deviation, phones: r.phones.map((p) => ({ ...p, heardAs: p.heardAs ?? null })) }
    } catch (e) {
      throw new EngineError(codeOf(e))
    }
  }
}
