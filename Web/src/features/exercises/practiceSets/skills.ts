import type { Skill } from '../../home/types'

// Kỹ năng và trình độ của đề luyện tập: khai báo một chỗ, CMS và học viên cùng dùng.
export const PRACTICE_SKILLS = [
  ['GRAMMAR', 'Ngữ pháp'],
  ['VOCABULARY', 'Từ vựng'],
  ['LISTENING', 'Nghe'],
  ['READING', 'Đọc'],
  ['WRITING', 'Viết'],
  ['SPEAKING', 'Nói'],
] as const
export type PracticeSkill = (typeof PRACTICE_SKILLS)[number][0]
export const skillLabel = (s: string) => PRACTICE_SKILLS.find(([k]) => k === s)?.[1] ?? s

// Icon theo kỹ năng của skillMeta (Từ vựng và Ngữ pháp dùng chung).
export const skillIcon: Record<PracticeSkill, Skill> = {
  GRAMMAR: 'GRAMMAR_VOCAB',
  VOCABULARY: 'GRAMMAR_VOCAB',
  LISTENING: 'LISTENING',
  READING: 'READING',
  WRITING: 'WRITING',
  SPEAKING: 'SPEAKING',
}

export const skillDesc: Record<PracticeSkill, string> = {
  GRAMMAR: 'Cấu trúc câu, thì, từ nối và sửa lỗi.',
  VOCABULARY: 'Từ và cụm từ theo chủ đề.',
  LISTENING: 'Nghe hiểu ý chính và chi tiết.',
  READING: 'Đọc hiểu, dò thông tin và suy luận.',
  WRITING: 'Viết theo đề và nhận phản hồi từ Cam.',
  SPEAKING: 'Luyện nói và nhận đánh giá từ Cam.',
}

// Viết và Nói do Cam chấm, tốn lượt chấm.
export const isCamGraded = (s: string) => s === 'WRITING' || s === 'SPEAKING'

export const PRACTICE_LEVELS = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2'] as const

// Màu ô bìa mặc định khi đề chưa có ảnh.
export const skillTone: Record<PracticeSkill, string> = {
  GRAMMAR: 'bg-brand-soft text-brand-strong',
  VOCABULARY: 'bg-success-bg text-success-fg',
  LISTENING: 'bg-[#e8f0ff] text-[#203c4b]',
  READING: 'bg-subtle text-brand-strong',
  WRITING: 'bg-danger-bg text-danger-fg',
  SPEAKING: 'bg-muted text-ink-secondary',
}
