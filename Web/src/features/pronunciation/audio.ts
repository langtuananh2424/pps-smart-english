// FR-AI-05, system-design 5.9 bước 1: xử lý âm thanh trước khi đưa vào mô hình. Hàm thuần để kiểm thử không cần trình duyệt.

/** Gộp các kênh thành một kênh bằng trung bình. */
export function toMono(channels: Float32Array[]): Float32Array {
  if (channels.length === 0) return new Float32Array(0)
  if (channels.length === 1) return channels[0]
  const n = Math.min(...channels.map((c) => c.length))
  const out = new Float32Array(n)
  for (const c of channels) for (let i = 0; i < n; i++) out[i] += c[i]
  for (let i = 0; i < n; i++) out[i] /= channels.length
  return out
}

/**
 * Đổi tần số lấy mẫu. Hạ tần số thì lấy trung bình cửa sổ (lọc thông thấp đơn giản, đỡ răng cưa);
 * tăng tần số thì nội suy tuyến tính. Chỉ là dự phòng khi trình duyệt không tự đổi được (OfflineAudioContext).
 */
export function resample(input: Float32Array, fromRate: number, toRate: number): Float32Array {
  if (fromRate === toRate || input.length === 0) return input
  const ratio = fromRate / toRate
  const n = Math.max(1, Math.round(input.length / ratio))
  const out = new Float32Array(n)
  if (ratio > 1) {
    for (let i = 0; i < n; i++) {
      const start = Math.floor(i * ratio)
      const end = Math.min(input.length, Math.max(start + 1, Math.floor((i + 1) * ratio)))
      let sum = 0
      for (let j = start; j < end; j++) sum += input[j]
      out[i] = sum / (end - start)
    }
  } else {
    for (let i = 0; i < n; i++) {
      const pos = i * ratio
      const j = Math.floor(pos)
      const next = Math.min(j + 1, input.length - 1)
      out[i] = input[j] + (input[next] - input[j]) * (pos - j)
    }
  }
  return out
}

export interface TrimOptions {
  frameMs?: number
  /** Khung có RMS dưới tỉ lệ này so với khung to nhất thì coi là lặng. */
  relativeThreshold?: number
  /** Cả đoạn có RMS lớn nhất dưới mức này thì coi như im lặng hoàn toàn. */
  absoluteFloor?: number
  /** Giữ thêm một chút trước và sau để không cụt phụ âm đầu/cuối. */
  padMs?: number
}

/** Cắt lặng đầu và cuối theo RMS từng khung so với khung to nhất. Im lặng hoàn toàn thì trả mảng rỗng. */
export function trimSilence(x: Float32Array, rate: number, opts: TrimOptions = {}): Float32Array {
  const { frameMs = 20, relativeThreshold = 0.1, absoluteFloor = 1e-3, padMs = 80 } = opts
  const frame = Math.max(1, Math.round((rate * frameMs) / 1000))
  const frames = Math.ceil(x.length / frame)
  if (frames === 0) return x
  const rms = new Float64Array(frames)
  let peak = 0
  for (let f = 0; f < frames; f++) {
    const s = f * frame
    const e = Math.min(x.length, s + frame)
    let sum = 0
    for (let i = s; i < e; i++) sum += x[i] * x[i]
    rms[f] = Math.sqrt(sum / (e - s))
    peak = Math.max(peak, rms[f])
  }
  if (peak < absoluteFloor) return new Float32Array(0)
  const limit = peak * relativeThreshold
  let first = 0
  while (rms[first] < limit) first++
  let last = frames - 1
  while (rms[last] < limit) last--
  const pad = Math.round((rate * padMs) / 1000)
  return x.slice(Math.max(0, first * frame - pad), Math.min(x.length, (last + 1) * frame + pad))
}

/** Chuẩn hóa trung bình 0, phương sai 1 như do_normalize của Wav2Vec2FeatureExtractor. */
export function normalize(x: Float32Array): Float32Array {
  const n = x.length
  if (n === 0) return x
  let mean = 0
  for (let i = 0; i < n; i++) mean += x[i]
  mean /= n
  let v = 0
  for (let i = 0; i < n; i++) v += (x[i] - mean) ** 2
  const scale = 1 / Math.sqrt(v / n + 1e-7)
  const out = new Float32Array(n)
  for (let i = 0; i < n; i++) out[i] = (x[i] - mean) * scale
  return out
}

/** Giới hạn độ dài để thời gian chạy mô hình không vượt dự tính. */
export function capLength(x: Float32Array, rate: number, maxMs: number): Float32Array {
  const max = Math.floor((rate * maxMs) / 1000)
  return x.length > max ? x.slice(0, max) : x
}

/** Âm thanh 16 kHz một kênh → đầu vào mô hình: cắt lặng, giới hạn độ dài, chuẩn hóa. Rỗng nghĩa là chưa nghe thấy gì. */
export function prepareForModel(x: Float32Array, rate: number, maxMs: number): Float32Array {
  return normalize(capLength(trimSilence(x, rate), rate, maxMs))
}
