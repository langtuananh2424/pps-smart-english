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
