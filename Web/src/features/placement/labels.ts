import type { Level } from './types'

export const SKILL_LABEL: Record<string, string> = { LISTENING: 'Nghe', READING: 'Đọc', GRAMMAR: 'Ngữ pháp', WRITING: 'Viết', SPEAKING: 'Nói' }
export const levelLabel = (level: Level) => level === 'PRE_A1' ? 'Dưới A1' : level
// Tên kỹ năng trên đầu Part giữ tiếng Anh như đề thi (D-261).
export const SKILL_TITLE: Record<string, string> = { LISTENING: 'Listening', READING: 'Reading', GRAMMAR: 'Grammar' }
