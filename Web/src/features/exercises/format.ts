import { fold } from '../courses/format'
import { FAMILIES, familyOf, labelOf, type Family } from './questionTypes'
import type { ExamStatus, ExerciseStats, TypeStat } from './types'

type ExerciseStatsWeakest = ExerciseStats['weakest'] | undefined

// Tên kỹ năng (khớp SKILL_LABEL của CMS đề thi và skillLabel của bài giảng).
export const skillName: Record<string, string> = { LISTENING: 'Nghe', READING: 'Đọc', GRAMMAR: 'Ngữ pháp', GRAMMAR_VOCAB: 'Ngữ pháp & Từ vựng', WRITING: 'Viết', SPEAKING: 'Nói' }
export { labelOf, familyOf, familyLabel, type Family } from './questionTypes'

// Viết/Nói do AI chấm: không có độ chính xác đúng/sai.
// Video phản xạ (D-158): câu nói theo mốc video của nhóm, chấm như Nói gắn lượt.
// D-202: SPEAKING với biến thể VIDEO_*; tên biến thể cũng là reflexType gửi engine.
export const isReflexType = (type: string, variant?: string | null) => type === 'SPEAKING' && !!variant?.startsWith('VIDEO_')
// D-183: bộ Luyện phản xạ nói, cả bộ là một màn riêng, chấm khi nộp bài.
export const isReflexSet = (type: string) => type === 'SPEAKING_REFLEX'
// D-248: Clip phản xạ ba bước (viết dạng chat, tập nói, nói theo clip), cả clip là một màn riêng, chấm khi nộp bài.
export const isReflexClip = (type: string) => type === 'REFLEX_CLIP'
export const isAiType = (type: string) => type === 'WRITING' || type === 'SPEAKING' || isReflexSet(type) || isReflexClip(type)

export const percent = (n: number | null | undefined) => (n == null ? '—' : `${Math.round(n)}%`)

// Độ chính xác của khóa từ MyCourse; chưa làm câu nào → null (không hiện huy hiệu).
export const courseAccuracy = (answered?: number, correct?: number) =>
  answered ? Math.round(((correct ?? 0) * 100) / answered) : null

export const statFamily = (t: TypeStat) => ((t.family as Family | undefined) ?? familyOf(t.type))

// Dòng yếu nhất: so cả type và họ (D-193); máy chủ cũ không gửi family thì chỉ so type.
export const isWeakest = (w: ExerciseStatsWeakest, t: TypeStat) => w != null && w.type === t.type && (w.family == null || w.family === statFamily(t))

export interface TypeGroup {
  family: Family
  label: string
  types: TypeStat[]
}

// Nhóm theo họ dạng câu, giữ thứ tự cố định; bỏ họ không có dạng nào; lọc theo tên (không phân biệt dấu).
export function groupTypes(byType: TypeStat[], family: Family | null, query: string): TypeGroup[] {
  const q = fold(query.trim())
  return FAMILIES.filter((f) => !family || f.code === family)
    .map((f) => ({
      family: f.code,
      label: f.label,
      types: byType.filter((t) => statFamily(t) === f.code && (!q || fold(labelOf(t.type)).includes(q))),
    }))
    .filter((g) => g.types.length > 0)
}

export const familiesIn = (byType: TypeStat[]): Family[] => FAMILIES.map((f) => f.code).filter((f) => byType.some((t) => statFamily(t) === f))

export type ExamView =
  | { kind: 'hidden' }
  | { kind: 'locked'; subtitle: string }
  | { kind: 'buy'; subtitle: string }
  | { kind: 'open'; subtitle: string; label: 'Làm bài thi' | 'Làm tiếp'; bankId: number }

// Thẻ bài thi khóa: ẩn khi không có đề; khóa hiện lý do; mở thì "Làm tiếp" nếu có lượt đang dở.
export function examView(s: ExamStatus | null | undefined): ExamView {
  if (!s || s.bankId == null) return { kind: 'hidden' }
  const attempts = `${s.attemptsUsed}/${s.attemptsAllowed} lượt`
  if (s.unlocked) {
    const inProgress = s.inProgressAttemptId != null
    return { kind: 'open', bankId: s.bankId, label: inProgress ? 'Làm tiếp' : 'Làm bài thi', subtitle: inProgress ? `Đang làm dở · ${attempts}` : `Đã thi ${attempts}` }
  }
  const subtitle =
    s.reason === 'PROGRESS'
      ? `Hoàn thành ≥ ${s.requiredPercent}% bài học để mở · hiện ${s.progressPercent}%`
      : s.reason === 'ATTEMPTS_EXHAUSTED'
        ? `Đã dùng hết ${attempts}`
        : s.reason === 'PURCHASE_REQUIRED'
          ? 'Cần mua khóa để thi'
          : 'Cần đăng ký khóa học để làm bài thi'
  if (s.reason === 'PURCHASE_REQUIRED') return { kind: 'buy', subtitle }
  return { kind: 'locked', subtitle }
}

export type BandView = { kind: 'value'; text: string } | { kind: 'none' }
export const bandView = (band: { value: number } | null | undefined): BandView =>
  band ? { kind: 'value', text: band.value === 0 ? '0' : band.value.toFixed(1) } : { kind: 'none' }

export const quotaPeriod: Record<string, string> = { WEEK: 'tuần này', MONTH: 'tháng này' }

export const bandSourceLabel: Record<string, string> = { EXAM: 'từ bài thi khóa', PLACEMENT: 'từ kiểm tra đầu vào' }
