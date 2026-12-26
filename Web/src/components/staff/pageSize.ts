// Số dòng mỗi trang, nhân sự chọn một lần dùng cho mọi danh sách có số trang; nhớ theo trình duyệt (D-223).
import { useSyncExternalStore } from 'react'

export const PAGE_SIZES = [10, 15, 20, 50, 100] // máy chủ chặn tối đa 100
const DEFAULT = 20
const KEY = 'pps.staff.page-size'

const read = () => {
  try {
    const n = Number(localStorage.getItem(KEY))
    return PAGE_SIZES.includes(n) ? n : DEFAULT
  } catch {
    return DEFAULT
  }
}
// Giữ trong bộ nhớ để vẫn đổi được khi trình duyệt chặn localStorage.
let current = read()
const listeners = new Set<() => void>()

export function setPageSize(n: number) {
  current = n
  try {
    localStorage.setItem(KEY, String(n))
  } catch {
    /* bị chặn: chỉ nhớ trong phiên */
  }
  listeners.forEach((l) => l())
}

const subscribe = (l: () => void) => {
  listeners.add(l)
  return () => void listeners.delete(l)
}
export const usePageSize = () => useSyncExternalStore(subscribe, () => current)
