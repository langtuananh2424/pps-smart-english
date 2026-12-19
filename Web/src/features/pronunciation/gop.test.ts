import { describe, expect, it } from 'vitest'
import vectors from './gop.vectors.json'
import { minFrames, scoreWord } from './gop'

type Vector = { T: number; V: number; blankId: number; target: number[]; logits: number[]; expected: ReturnType<typeof scoreWord> }

// Vector sinh bởi tools/pronunciation/gop_reference.py (duyệt hết mọi đường), nên kiểm được cả Viterbi lẫn công thức GOP.
describe('gop', () => {
  it.each((vectors as Vector[]).map((v, i) => [i, v] as const))('khớp đáp án tham chiếu, ca %i', (_, v) => {
    const got = scoreWord(v)
    if (v.expected === null) {
      expect(got).toBeNull()
      return
    }
    expect(got).not.toBeNull()
    expect(got!.wordScore).toBe(v.expected.wordScore)
    expect(got!.deviation).toBeCloseTo(v.expected.deviation, 9)
    got!.phones.forEach((p, i) => {
      const e = v.expected!.phones[i]
      expect(p.phone).toBe(e.phone)
      expect(p.gop).toBeCloseTo(e.gop, 9)
      expect(p.score).toBe(e.score)
      expect(p.heardAs).toBe(e.heardAs)
    })
  })

  it('âm lặp liền nhau cần thêm một khung blank', () => {
    expect(minFrames([1, 1, 2])).toBe(4)
    expect(minFrames([1, 2, 1])).toBe(3)
  })

  it('đọc đúng thì điểm gần 100, đọc nhầm thì chỉ ra âm nghe được', () => {
    // 4 khung, V=3 (0 blank). Đích [1,2]: khung 0-1 rõ âm 1, khung 2-3 rõ âm 2.
    const sure = (v: number) => [0, 1, 2].map((x) => (x === v ? 10 : -10))
    const good = scoreWord({ logits: [...sure(1), ...sure(1), ...sure(2), ...sure(2)], T: 4, V: 3, blankId: 0, target: [1, 2] })!
    expect(good.wordScore).toBe(100)
    expect(good.phones.every((p) => p.heardAs === null)).toBe(true)
    // Đọc âm 1 suốt: âm 2 bị nghe thành 1.
    const bad = scoreWord({ logits: [...sure(1), ...sure(1), ...sure(1), ...sure(1)], T: 4, V: 3, blankId: 0, target: [1, 2] })!
    expect(bad.phones[1].heardAs).toBe(1)
    expect(bad.phones[1].score).toBe(0)
    expect(bad.wordScore).toBeLessThan(60)
  })
})
