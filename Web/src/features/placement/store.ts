import type { AttemptRef, Saved, Texts } from './types'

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

// Lượt khách đang làm hoặc vừa nộp trong tab này. Đóng tab là hết, để người dùng sau trên máy chung không thấy kết quả (D-262).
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

// Lượt khách đã hết giờ mà không phải làm trong tab này: có thể của người dùng trước, không được mở ra kết quả.
export const isStaleGuest = (s: Saved) => !!s.guestToken && !s.submitted && s.deadlineMs <= Date.now() && loadResultRef()?.attemptId !== s.attemptId

// Lượt khách làm bằng link: giữ qua nhiều lần mở trang để vào thi đúng giờ. Chỉ id và token, không mã, tên, số.
const LIVE = 'pps.placement.live'
export function saveLive({ attemptId, guestToken }: AttemptRef) {
  try {
    localStorage.setItem(LIVE, JSON.stringify({ attemptId, guestToken }))
  } catch { /* không lưu được */ }
}

export function loadLive(): AttemptRef | null {
  try {
    return JSON.parse(localStorage.getItem(LIVE) ?? 'null') as AttemptRef | null
  } catch {
    return null
  }
}

export function clearLive() {
  try {
    localStorage.removeItem(LIVE)
  } catch { /* không xóa được */ }
}

// Bài Viết trên máy; pending = còn chữ chưa gửi được lên máy chủ.
const writingKey = (id: number) => `${keyOf(id)}.writing`
export function saveWritingLocal(id: number, texts: Texts, pending: boolean) {
  try {
    localStorage.setItem(writingKey(id), JSON.stringify({ texts, pending }))
  } catch { /* không lưu được */ }
}

export function loadWritingLocal(id: number): { texts: Texts; pending: boolean } | null {
  try {
    return JSON.parse(localStorage.getItem(writingKey(id)) ?? 'null') as { texts: Texts; pending: boolean } | null
  } catch {
    return null
  }
}

// Bắt đầu lượt mới: dọn bài Viết của những lượt khác còn sót trên máy dùng chung.
export function clearOtherWriting(keepId: number) {
  try {
    for (const key of Object.keys(localStorage)) {
      if (/^pps\.placement\.\d+\.writing$/.test(key) && key !== writingKey(keepId)) localStorage.removeItem(key)
    }
  } catch { /* không xóa được */ }
}

export function clearWritingLocal(id: number) {
  try {
    localStorage.removeItem(writingKey(id))
  } catch { /* không xóa được */ }
}
