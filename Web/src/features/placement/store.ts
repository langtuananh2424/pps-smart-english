import type { AttemptRef, Saved } from './types'

const CURRENT = 'pps.placement.current'
const keyOf = (id: number) => `pps.placement.${id}`
// id của lượt, hoặc `lượt.kỹ năng` với lượt làm từng phần.
export const uiKey = (id: number | string) => `pps.placement.${id}.ui`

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

// Nháp của một phần trên máy, tách theo lượt và kỹ năng; pending = còn thay đổi chưa gửi được lên máy chủ.
export const stepId = (id: number, skill: string) => `${id}.${skill.toLowerCase()}`
const draftKey = (id: number, skill: string) => `pps.placement.${stepId(id, skill)}`
const STEP_KEY = /^pps\.placement\.(\d+)\.(listening|reading|grammar|writing)(\.ui)?$/

export function saveStepDraft<T>(id: number, skill: string, value: T, pending: boolean) {
  try {
    localStorage.setItem(draftKey(id, skill), JSON.stringify({ value, pending }))
  } catch { /* không lưu được */ }
}

export function loadStepDraft<T>(id: number, skill: string): { value: T; pending: boolean } | null {
  try {
    return JSON.parse(localStorage.getItem(draftKey(id, skill)) ?? 'null') as { value: T; pending: boolean } | null
  } catch {
    return null
  }
}

export function clearStepDraft(id: number, skill: string) {
  try {
    localStorage.removeItem(draftKey(id, skill))
    localStorage.removeItem(uiKey(stepId(id, skill)))
  } catch { /* không xóa được */ }
}

function eachStepKey(run: (key: string, attemptId: number) => void) {
  try {
    for (const key of Object.keys(localStorage)) {
      const m = STEP_KEY.exec(key)
      if (m) run(key, Number(m[1]))
    }
  } catch { /* không đọc được */ }
}

export const clearDrafts = (attemptId: number) => eachStepKey((key, id) => { if (id === attemptId) localStorage.removeItem(key) })
// Bắt đầu lượt mới: dọn nháp của những lượt khác còn sót trên máy dùng chung.
export const clearOtherDrafts = (keepId: number) => eachStepKey((key, id) => { if (id !== keepId) localStorage.removeItem(key) })

// Vào lại bằng mã: bài có thể đã làm tiếp ở máy khác, nên bản của máy chủ thắng thay đổi cũ chưa gửi trên máy này.
export const yieldDrafts = (attemptId: number) =>
  eachStepKey((key, id) => {
    if (id !== attemptId || key.endsWith('.ui')) return
    const draft = JSON.parse(localStorage.getItem(key) ?? 'null') as { value: unknown } | null
    if (draft) localStorage.setItem(key, JSON.stringify({ value: draft.value, pending: false }))
  })
