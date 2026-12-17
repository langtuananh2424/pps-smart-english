import type { ForcedRule } from './api'

// Ngưỡng đạt của bài giao Luyện ép (FR-EX-10). Ô nhập giữ dạng chuỗi để cho phép để trống.
export interface Threshold {
  mode: 'TOTAL' | 'PART'
  total: string
  parts: Record<number, string>
  meta: ForcedRule['parts']
  play: string
  hint: string
  wrong: string
  limits: { play: number; hint: number; wrong: number; hasAudio: boolean }
}

export const initThreshold = (r: ForcedRule): Threshold => ({
  mode: r.thresholdMode === 'PART' && r.parts.length > 0 ? 'PART' : 'TOTAL',
  total: String(r.passPctTotal),
  parts: Object.fromEntries(r.parts.map((p) => [p.groupId, p.passPct == null ? '' : String(p.passPct)])),
  meta: r.parts,
  play: String(r.playLimit),
  hint: String(r.hintEveryN),
  wrong: String(r.wrongThreshold),
  limits: { play: r.maxPlayLimit, hint: r.maxHintEveryN, wrong: r.maxWrongThreshold, hasAudio: r.hasAudio },
})

// Số nguyên 1 đến 100.
export const validPct = (v: string) => /^\d+$/.test(v.trim()) && Number(v) >= 1 && Number(v) <= 100

// Số nguyên từ 1 tới mức tối đa.
export const validInt = (v: string, max: number) => /^\d+$/.test(v.trim()) && Number(v) >= 1 && Number(v) <= max

// Từng phần: ô trống = không bắt buộc, phải có ít nhất một ô có số.
export function thresholdOk(t: Threshold) {
  const nums = (!t.limits.hasAudio || validInt(t.hint, t.limits.hint)) && validInt(t.wrong, t.limits.wrong) && (!t.limits.hasAudio || validInt(t.play, t.limits.play))
  if (!nums) return false
  if (t.mode === 'TOTAL') return validPct(t.total)
  const filled = t.meta.map((p) => t.parts[p.groupId] ?? '').filter((v) => v.trim() !== '')
  return filled.length > 0 && filled.every(validPct)
}

export const partName = (title: string | null, i: number) => title?.trim() || `Phần ${i + 1}`

// Gửi đúng một kiểu ngưỡng.
export const thresholdBody = (t: Threshold) => ({
  ...(t.mode === 'TOTAL'
    ? { passPctTotal: Number(t.total) }
    : { groupThresholds: t.meta.filter((p) => (t.parts[p.groupId] ?? '').trim() !== '').map((p) => ({ groupId: p.groupId, passPct: Number(t.parts[p.groupId]) })) }),
  ...(t.limits.hasAudio && { playLimit: Number(t.play) }), // bài Đọc không có audio nên không gửi
  hintEveryN: Number(t.hint),
  wrongThreshold: Number(t.wrong),
})

// Các dòng bước 3 cho ba con số.
export const countsSummary = (t: Threshold) => [
  ...(t.limits.hasAudio ? [{ label: 'Số lần nghe', value: String(Number(t.play)) }] : []),
  ...(t.limits.hasAudio ? [{ label: 'Hiện câu sai sau', value: `${Number(t.hint)} lượt` }] : []), // bài Đọc không có danh sách câu sai nhiều
  { label: t.limits.hasAudio ? 'Sai nhiều từ' : 'Gợi ý khi sai từ', value: `${Number(t.wrong)} lần` },
]

export const thresholdSummary = (t: Threshold) =>
  t.mode === 'TOTAL'
    ? `Cả bài ${Number(t.total)}%`
    : t.meta.flatMap((p, i) => ((t.parts[p.groupId] ?? '').trim() ? [`${partName(p.title, i)}: ${Number(t.parts[p.groupId])}%`] : [])).join(' · ')
