// FR-AI-05, system-design 5.9: GOP dựa trên CTC cho một từ đã biết trước. Hàm thuần, không I/O,
// để bản Dart sau này chạy cùng bộ vector kiểm thử (gop.vectors.json).

export interface GopInput {
  /** Logits theo khung, dàn phẳng T × V (hàng = khung). */
  logits: Float32Array | number[]
  T: number
  V: number
  blankId: number
  /** Id token của chuỗi âm đích q1..qN. */
  target: number[]
}

export interface PhoneScore {
  /** Id token âm đích. */
  phone: number
  /** Trung bình (lp đích − lp không-blank cao nhất) trên các khung của âm; ≤ 0, gần 0 là chắc đúng. */
  gop: number
  /** 100·exp(gop): tỉ lệ xác suất âm đích so với âm mạnh nhất, quy về 0–100. */
  score: number
  /** Âm không-blank nghe rõ nhất trên các khung đó, null nếu chính là âm đích. */
  heardAs: number | null
}

export interface GopResult {
  wordScore: number
  phones: PhoneScore[]
  /** (log-prob đường tự do tốt nhất − log-prob đường ép buộc) / T; lớn nghĩa là có thể đã đọc từ khác. */
  deviation: number
}

/** Số khung tối thiểu: mỗi âm một khung, thêm một blank giữa hai âm giống nhau liền nhau. */
export function minFrames(target: number[]): number {
  let n = target.length
  for (let i = 1; i < target.length; i++) if (target[i] === target[i - 1]) n++
  return n
}

export function logSoftmax(logits: ArrayLike<number>, T: number, V: number): Float64Array {
  const out = new Float64Array(T * V)
  for (let t = 0; t < T; t++) {
    const o = t * V
    let max = -Infinity
    for (let v = 0; v < V; v++) max = Math.max(max, logits[o + v])
    let sum = 0
    for (let v = 0; v < V; v++) sum += Math.exp(logits[o + v] - max)
    const lse = max + Math.log(sum)
    for (let v = 0; v < V; v++) out[o + v] = logits[o + v] - lse
  }
  return out
}

/**
 * Viterbi CTC trên chuỗi mở rộng blank q1 blank … qN blank. Trả với mỗi khung chỉ số âm (0..N-1) hoặc -1 nếu là blank,
 * kèm log-prob của đường tốt nhất. null nếu không căn được (T quá ngắn).
 */
export function forcedAlign(lp: Float64Array, T: number, V: number, blankId: number, target: number[]): { phoneOfFrame: Int32Array; logProb: number } | null {
  const N = target.length
  if (N === 0 || T < minFrames(target)) return null
  const S = 2 * N + 1
  const tok = (s: number) => (s % 2 === 0 ? blankId : target[(s - 1) >> 1])
  let prev = new Float64Array(S).fill(-Infinity)
  let cur = new Float64Array(S)
  const back = new Int8Array(T * S) // bước lùi: 0 ở yên, 1 từ s-1, 2 từ s-2
  prev[0] = lp[tok(0)]
  prev[1] = lp[tok(1)]
  for (let t = 1; t < T; t++) {
    const o = t * V
    for (let s = 0; s < S; s++) {
      let best = prev[s]
      let step = 0
      if (s >= 1 && prev[s - 1] > best) {
        best = prev[s - 1]
        step = 1
      }
      if (s >= 2 && s % 2 === 1 && tok(s) !== tok(s - 2) && prev[s - 2] > best) {
        best = prev[s - 2]
        step = 2
      }
      cur[s] = best + lp[o + tok(s)]
      back[t * S + s] = step
    }
    ;[prev, cur] = [cur, prev]
  }
  let s = prev[S - 1] >= prev[S - 2] ? S - 1 : S - 2
  const logProb = prev[s]
  if (!Number.isFinite(logProb)) return null
  const phoneOfFrame = new Int32Array(T)
  for (let t = T - 1; t >= 0; t--) {
    phoneOfFrame[t] = s % 2 === 1 ? (s - 1) >> 1 : -1
    if (t > 0) s -= back[t * S + s]
  }
  return { phoneOfFrame, logProb }
}

/** Có khung nào mà mô hình nghe ra một âm (không phải blank) mạnh nhất không. */
function heardAnyPhone(lp: Float64Array, T: number, V: number, blankId: number): boolean {
  for (let t = 0; t < T; t++) {
    let best = 0
    for (let v = 1; v < V; v++) if (lp[t * V + v] > lp[t * V + best]) best = v
    if (best !== blankId) return true
  }
  return false
}

/**
 * Chấm một từ. null nếu không căn được (đoạn ghi quá ngắn so với số âm) hoặc mô hình không nghe ra âm nào (ồn, thở):
 * GOP chỉ so với âm không-blank nên khung toàn blank sẽ cho điểm cao giả.
 */
export function scoreWord({ logits, T, V, blankId, target }: GopInput): GopResult | null {
  const lp = logSoftmax(logits, T, V)
  if (!heardAnyPhone(lp, T, V, blankId)) return null
  const aligned = forcedAlign(lp, T, V, blankId, target)
  if (!aligned) return null
  const N = target.length
  const gopSum = new Float64Array(N)
  const frames = new Int32Array(N)
  const meanLp = Array.from({ length: N }, () => new Float64Array(V))
  let free = 0
  for (let t = 0; t < T; t++) {
    const o = t * V
    let frameMax = -Infinity
    let nonBlankMax = -Infinity
    for (let v = 0; v < V; v++) {
      frameMax = Math.max(frameMax, lp[o + v])
      if (v !== blankId) nonBlankMax = Math.max(nonBlankMax, lp[o + v])
    }
    free += frameMax // đường tự do tốt nhất = lấy max từng khung
    const i = aligned.phoneOfFrame[t]
    if (i < 0) continue
    gopSum[i] += lp[o + target[i]] - nonBlankMax
    frames[i]++
    for (let v = 0; v < V; v++) meanLp[i][v] += lp[o + v]
  }
  const phones: PhoneScore[] = target.map((phone, i) => {
    const gop = gopSum[i] / frames[i] // căn chỉnh ép buộc luôn cho mỗi âm ít nhất một khung
    let heard = -1
    for (let v = 0; v < V; v++) if (v !== blankId && (heard < 0 || meanLp[i][v] > meanLp[i][heard])) heard = v
    return { phone, gop, score: Math.round(100 * Math.exp(gop)), heardAs: heard === phone ? null : heard }
  })
  const wordScore = Math.round(phones.reduce((a, p) => a + 100 * Math.exp(p.gop), 0) / N)
  return { wordScore, phones, deviation: (free - aligned.logProb) / T }
}
