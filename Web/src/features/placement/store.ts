import type { AttemptRef, Saved } from './types'

const CURRENT = 'pps.placement.current'
const keyOf = (id: number) => `pps.placement.${id}`
export const uiKey = (id: number) => `${keyOf(id)}.ui`

// localStorage có thể lỗi (chế độ riêng tư, đầy bộ nhớ): bỏ qua, màn vẫn chạy nhờ draft trên server.
export function saveLocal(s: Saved) {
  try {
    localStorage.setItem(keyOf(s.attemptId), JSON.stringify(s))
    localStorage.setItem(CURRENT, String(s.attemptId))
  } catch { /* không lưu được */ }
}

export function loadLocal(): Saved | null {
  try {
    const id = localStorage.getItem(CURRENT)
    const raw = id && localStorage.getItem(keyOf(Number(id)))
    const s = raw ? (JSON.parse(raw) as Saved) : null
    return s && s.attemptId === Number(id) ? s : null
  } catch {
    return null
  }
}

export function clearLocal(attemptId: number) {
  try {
    localStorage.removeItem(keyOf(attemptId))
    localStorage.removeItem(uiKey(attemptId))
    if (localStorage.getItem(CURRENT) === String(attemptId)) localStorage.removeItem(CURRENT)
  } catch { /* không xóa được */ }
}

export function clearUi(attemptId: number) {
  try {
    localStorage.removeItem(uiKey(attemptId))
  } catch { /* không xóa được */ }
}

// Kết quả của khách: chỉ sống trong tab để người dùng sau trên máy chung không thấy (D-262).
const RESULT = 'pps.placement.result'
export function saveResultRef({ attemptId, guestToken }: AttemptRef) {
  try {
    sessionStorage.setItem(RESULT, JSON.stringify({ attemptId, guestToken }))
  } catch { /* không lưu được */ }
}

export function loadResultRef(): AttemptRef | null {
  try {
    return JSON.parse(sessionStorage.getItem(RESULT) ?? 'null') as AttemptRef | null
  } catch {
    return null
  }
}

export function clearResultRef() {
  try {
    sessionStorage.removeItem(RESULT)
  } catch { /* không xóa được */ }
}
