import { EngineError, type EngineErrorCode, type WordResult, type WorkerRequest, type WorkerResponse } from './protocol'

// FR-AI-05: giao diện chấm phát âm mà màn hình dùng. Hai bản: Web Worker chạy mô hình trên máy (D-239) và gửi lên máy chủ
// (serverEngine.ts, D-242, mặc định). Màn hình chỉ biết interface này nên test thay được bằng bản giả.
export interface PronunciationEngine {
  /** Tải và làm nóng mô hình; gọi lại sau khi lỗi thì thử tải lại. */
  warmup(): Promise<void>
  /** Chấm âm thanh 16 kHz một kênh theo chuỗi âm của từ ("k æ t", D-242). Ném EngineError. */
  score(audio: Float32Array, phones: string): Promise<WordResult>
}

interface Waiter<T> {
  resolve: (v: T) => void
  reject: (e: EngineError) => void
}

/** Bọc Web Worker thành lời gọi Promise. Worker tạo khi cần lần đầu và giữ lại để không tải mô hình lần nữa. */
export class WorkerPronunciationEngine implements PronunciationEngine {
  private worker: Worker | null = null
  private warming: Promise<void> | null = null
  private warmWaiter: Waiter<void> | null = null
  private readonly pending = new Map<number, Waiter<WordResult>>()
  private nextId = 1

  constructor(private readonly createWorker: () => Worker) {}

  warmup(): Promise<void> {
    if (!this.warming) {
      const p = new Promise<void>((resolve, reject) => {
        this.warmWaiter = { resolve, reject }
      })
      this.warming = p
      p.catch(() => {
        if (this.warming === p) this.warming = null
      })
      this.post({ type: 'warmup' })
    }
    return this.warming
  }

  async score(audio: Float32Array, phones: string): Promise<WordResult> {
    await this.warmup()
    return new Promise<WordResult>((resolve, reject) => {
      const id = this.nextId++
      this.pending.set(id, { resolve, reject })
      // Chuyển quyền sở hữu bộ đệm sang worker thay vì sao chép.
      this.post({ type: 'score', id, audio, phones }, [audio.buffer as ArrayBuffer])
    })
  }

  private post(msg: WorkerRequest, transfer: Transferable[] = []) {
    let w: Worker
    try {
      w = this.ensureWorker()
    } catch {
      this.failAll('model_unavailable')
      return
    }
    w.postMessage(msg, transfer)
  }

  private ensureWorker(): Worker {
    if (this.worker) return this.worker
    const w = this.createWorker()
    w.onmessage = (e: MessageEvent<WorkerResponse>) => this.receive(e.data)
    // Không tải được mã worker (mạng, trình duyệt cũ không hỗ trợ module worker): coi như chưa chạy được mô hình.
    w.onerror = () => {
      w.terminate()
      if (this.worker === w) this.worker = null
      this.failAll('model_unavailable')
    }
    this.worker = w
    return w
  }

  private receive(m: WorkerResponse) {
    if (m.type === 'ready') {
      this.warmWaiter?.resolve()
      this.warmWaiter = null
    } else if (m.type === 'result') {
      this.pending.get(m.id)?.resolve(m.result)
      this.pending.delete(m.id)
    } else if (m.id === undefined) {
      this.warmWaiter?.reject(new EngineError(m.code))
      this.warmWaiter = null
    } else {
      this.pending.get(m.id)?.reject(new EngineError(m.code))
      this.pending.delete(m.id)
    }
  }

  private failAll(code: EngineErrorCode) {
    this.warmWaiter?.reject(new EngineError(code))
    this.warmWaiter = null
    this.pending.forEach((w) => w.reject(new EngineError(code)))
    this.pending.clear()
  }
}
