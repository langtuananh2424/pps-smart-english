// FR-AI-05: kiểu dữ liệu dùng chung giữa luồng chính và Web Worker chấm phát âm. Không import onnxruntime ở đây.

export type EngineErrorCode = 'model_unavailable' | 'too_short' | 'unknown_phone' | 'failed'

export class EngineError extends Error {
  constructor(readonly code: EngineErrorCode) {
    super(code)
    this.name = 'EngineError'
  }
}

export interface ScoredPhone {
  /** Tên âm ARPAbet, ví dụ "AE". */
  phone: string
  gop: number
  /** 0–100. */
  score: number
  /** Âm nghe rõ nhất khi khác âm đích; null nếu đúng âm đích hoặc là token đặc biệt. */
  heardAs: string | null
}

export interface WordResult {
  wordScore: number
  phones: ScoredPhone[]
  deviation: number
}

export type WorkerRequest = { type: 'warmup' } | { type: 'score'; id: number; audio: Float32Array; phones: string }

export type WorkerResponse =
  | { type: 'ready' }
  | { type: 'result'; id: number; result: WordResult }
  | { type: 'error'; id?: number; code: EngineErrorCode }
