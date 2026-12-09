import type { ReflexResult } from '../../speaking/types'

// Nhãn hiển thị; ngưỡng nhanh/chậm do máy chủ quyết định (cấu hình được) và trả về trong speed.
export const SPEED_LABEL: Record<NonNullable<ReflexResult['speed']>, string> = { FAST: 'Nhanh', NORMAL: 'Vừa', SLOW: 'Chậm' }
export const MEANING_LABEL: Record<NonNullable<ReflexResult['meaning']>, string> = { RIGHT: 'Đúng ý', PARTIAL: 'Gần đúng', WRONG: 'Chưa đúng ý' }
export const seconds = (ms: number) => `${(ms / 1000).toFixed(1)}s`
