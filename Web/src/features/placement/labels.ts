import type { Level } from './types'

export const SKILL_LABEL: Record<string, string> = { LISTENING: 'Nghe', READING: 'Đọc', GRAMMAR: 'Ngữ pháp' }
export const levelLabel = (level: Level) => level === 'PRE_A1' ? 'Dưới A1' : level
