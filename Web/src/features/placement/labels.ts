import type { Level } from './types'

export const SKILL_LABEL: Record<string, string> = { LISTENING: 'Nghe', READING: 'Đọc', GRAMMAR: 'Ngữ pháp', WRITING: 'Viết', SPEAKING: 'Nói' }
export const levelLabel = (level: Level) => level === 'PRE_A1' ? 'Dưới A1' : level
export const percentLevel = (percent: number, level: Level | null | undefined) => level ? `${percent}% · ${levelLabel(level)}` : `${percent}%`
// Tên kỹ năng trên đầu Part giữ tiếng Anh như đề thi (D-261).
export const SKILL_TITLE: Record<string, string> = { LISTENING: 'Listening', READING: 'Reading', GRAMMAR: 'Grammar' }

// Luôn hiện Nghe, Đọc, Ngữ pháp, Viết, Nói, không theo thứ tự khóa máy chủ trả.
const ORDER = ['LISTENING', 'READING', 'GRAMMAR', 'WRITING', 'SPEAKING']
export const inSkillOrder = <T,>(skills: Partial<Record<string, T>> | null | undefined) =>
  ORDER.flatMap((skill) => (skills?.[skill] ? [[skill, skills[skill]] as [string, T]] : []))
