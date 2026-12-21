import { capLength, normalize, prepareForModel, resample, toMono, trimSilence } from './audio'

const tone = (n: number, amp = 0.5, period = 40) => Float32Array.from({ length: n }, (_, i) => amp * Math.sin((2 * Math.PI * i) / period))
const concat = (...parts: Float32Array[]) => {
  const out = new Float32Array(parts.reduce((a, p) => a + p.length, 0))
  let o = 0
  for (const p of parts) {
    out.set(p, o)
    o += p.length
  }
  return out
}

describe('audio', () => {
  test('toMono lấy trung bình các kênh, một kênh giữ nguyên', () => {
    const a = Float32Array.from([1, 0, 0.5])
    expect(toMono([a])).toBe(a)
    expect(Array.from(toMono([a, Float32Array.from([0, 1, 0.5])]))).toEqual([0.5, 0.5, 0.5])
    expect(toMono([]).length).toBe(0)
  })

  test('resample 48 kHz → 16 kHz: độ dài một phần ba, tín hiệu hằng giữ nguyên', () => {
    const out = resample(new Float32Array(4800).fill(0.25), 48000, 16000)
    expect(out.length).toBe(1600)
    expect(out.every((x) => Math.abs(x - 0.25) < 1e-6)).toBe(true)
  })

  test('resample 8 kHz → 16 kHz nội suy tuyến tính', () => {
    const out = resample(Float32Array.from([0, 1, 0]), 8000, 16000)
    expect(out.length).toBe(6)
    expect(out[1]).toBeCloseTo(0.5)
    expect(out[2]).toBeCloseTo(1)
  })

  test('resample cùng tần số trả nguyên mảng', () => {
    const a = new Float32Array(10)
    expect(resample(a, 16000, 16000)).toBe(a)
  })

  test('trimSilence cắt lặng đầu cuối, giữ phần đệm', () => {
    const rate = 16000
    const x = concat(new Float32Array(8000), tone(4000), new Float32Array(8000))
    const y = trimSilence(x, rate, { padMs: 0 })
    expect(y.length).toBeGreaterThanOrEqual(4000)
    expect(y.length).toBeLessThanOrEqual(4000 + 2 * 320)
    const padded = trimSilence(x, rate, { padMs: 80 })
    expect(padded.length).toBeGreaterThan(y.length)
  })

  test('trimSilence im lặng hoàn toàn trả rỗng', () => {
    expect(trimSilence(new Float32Array(16000), 16000).length).toBe(0)
    expect(trimSilence(new Float32Array(16000).fill(1e-5), 16000).length).toBe(0)
  })

  test('normalize về trung bình 0, phương sai 1', () => {
    const y = normalize(Float32Array.from({ length: 1000 }, (_, i) => 3 + Math.sin(i)))
    const mean = y.reduce((a, b) => a + b, 0) / y.length
    const v = y.reduce((a, b) => a + (b - mean) ** 2, 0) / y.length
    expect(mean).toBeCloseTo(0, 5)
    expect(v).toBeCloseTo(1, 3)
    expect(normalize(new Float32Array(0)).length).toBe(0)
  })

  test('capLength giới hạn số mẫu', () => {
    expect(capLength(new Float32Array(64000), 16000, 3000).length).toBe(48000)
    expect(capLength(new Float32Array(100), 16000, 3000).length).toBe(100)
  })

  test('prepareForModel: im lặng thành rỗng, giọng nói thành chuỗi đã chuẩn hóa', () => {
    expect(prepareForModel(new Float32Array(16000), 16000, 3000).length).toBe(0)
    const y = prepareForModel(concat(new Float32Array(4000), tone(8000, 0.2)), 16000, 3000)
    expect(y.length).toBeGreaterThan(7000)
    expect(Math.max(...y)).toBeGreaterThan(1) // biên độ 0,2 đã được nâng về phương sai 1
  })
})
