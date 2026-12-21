import { prepareForModel } from './audio'
import { PRONUNCIATION } from './config'
import { scoreWord } from './gop'
import { EngineError, type WordResult, type WorkerRequest, type WorkerResponse } from './protocol'
import { UnknownPhoneError, type PhoneVocab } from './vocab'

// FR-AI-05: lõi chấm trong Web Worker, tách khỏi onnxruntime để kiểm thử bằng mô hình giả.

export interface AcousticModel {
  /** Âm thanh đã chuẩn hóa → logits dàn phẳng, dims [1, T, V]. */
  run(audio: Float32Array): Promise<{ data: Float32Array; dims: readonly number[] }>
}

export interface ScorerDeps {
  loadModel(): Promise<AcousticModel>
  loadVocab(): Promise<PhoneVocab>
}

export interface Scorer {
  warmup(): Promise<void>
  score(audio: Float32Array, phones: string): Promise<WordResult>
}

const WARMUP_SAMPLES = PRONUNCIATION.sampleRate // một giây lặng

export function createScorer(deps: ScorerDeps): Scorer {
  let loading: Promise<{ model: AcousticModel; vocab: PhoneVocab }> | null = null
  const load = () => {
    loading ??= (async () => {
      try {
        const [vocab, model] = await Promise.all([deps.loadVocab(), deps.loadModel()])
        // Lượt suy luận đầu chậm hơn hẳn (biên dịch WASM, cấp bộ nhớ): chạy giả một lần lúc mở popup.
        await model.run(new Float32Array(WARMUP_SAMPLES))
        return { model, vocab }
      } catch {
        loading = null // lần sau thử tải lại
        throw new EngineError('model_unavailable')
      }
    })()
    return loading
  }

  // Một phiên ONNX không chạy hai lượt cùng lúc: xếp hàng các lượt chấm.
  let queue: Promise<unknown> = Promise.resolve()
  const score = async (audio: Float32Array, phones: string): Promise<WordResult> => {
    const { model, vocab } = await load()
    let target: number[]
    try {
      target = vocab.idsOf(phones)
    } catch (e) {
      throw new EngineError(e instanceof UnknownPhoneError ? 'unknown_phone' : 'failed')
    }
    const input = prepareForModel(audio, PRONUNCIATION.sampleRate, PRONUNCIATION.maxRecordMs)
    if (input.length < (PRONUNCIATION.sampleRate * PRONUNCIATION.minSpeechMs) / 1000) throw new EngineError('too_short')
    let out: { data: Float32Array; dims: readonly number[] }
    try {
      out = await model.run(input)
    } catch {
      throw new EngineError('failed')
    }
    const [, T, V] = out.dims
    if (!T || !V || V < vocab.size || out.data.length < T * V) throw new EngineError('failed')
    const r = scoreWord({ logits: out.data, T, V, blankId: vocab.blankId, target })
    if (!r) throw new EngineError('too_short')
    return {
      wordScore: r.wordScore,
      deviation: r.deviation,
      phones: r.phones.map((p) => ({
        phone: vocab.nameOf(p.phone),
        gop: p.gop,
        score: p.score,
        heardAs: p.heardAs !== null && vocab.isPhone(p.heardAs) ? vocab.nameOf(p.heardAs) : null,
      })),
    }
  }

  return {
    warmup: async () => {
      await load()
    },
    score: (audio, phones) => {
      const run = queue.then(() => score(audio, phones))
      queue = run.catch(() => undefined)
      return run
    },
  }
}

const codeOf = (e: unknown) => (e instanceof EngineError ? e.code : 'failed')

/** Giao thức tin nhắn của worker: mỗi yêu cầu nhận đúng một phản hồi. */
export async function handleWorkerMessage(scorer: Scorer, msg: WorkerRequest, post: (m: WorkerResponse) => void): Promise<void> {
  if (msg.type === 'warmup') {
    try {
      await scorer.warmup()
      post({ type: 'ready' })
    } catch (e) {
      post({ type: 'error', code: codeOf(e) })
    }
    return
  }
  if (msg.type === 'score') {
    try {
      post({ type: 'result', id: msg.id, result: await scorer.score(msg.audio, msg.phones) })
    } catch (e) {
      post({ type: 'error', id: msg.id, code: codeOf(e) })
    }
  }
}
