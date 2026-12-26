import { useEffect, useState } from 'react'
import { useMedia } from '../ielts/useMedia'

const OPEN_KEY = 'pps-staff-nav-open'
const COLLAPSED_KEY = 'pps-staff-nav-collapsed'
// 768–1023px: sidebar mặc định thu gọn, mở rộng chỉ tạm thời (D-211).
const NARROW = '(max-width: 1023px)'

const read = (key: string) => {
  try {
    return localStorage.getItem(key)
  } catch {
    return null
  }
}
const write = (key: string, value: string) => {
  try {
    localStorage.setItem(key, value)
  } catch {
    /* localStorage bị chặn: bỏ qua, trạng thái chỉ sống trong phiên */
  }
}

function readOpen(): string[] {
  try {
    const v: unknown = JSON.parse(read(OPEN_KEY) ?? '[]')
    return Array.isArray(v) ? v.filter((x): x is string => typeof x === 'string') : []
  } catch {
    return []
  }
}

/** Các nhóm đang mở (nhiều nhóm cùng lúc, nhớ trên máy); nhóm chứa trang hiện tại tự mở mỗi lần chuyển trang. */
export function useOpenGroups(pathname: string, activeId?: string) {
  const [open, setOpen] = useState<string[]>(readOpen)

  useEffect(() => {
    if (activeId) setOpen((cur) => (cur.includes(activeId) ? cur : [...cur, activeId]))
  }, [pathname, activeId])

  useEffect(() => write(OPEN_KEY, JSON.stringify(open)), [open])

  const toggle = (id: string) => setOpen((cur) => (cur.includes(id) ? cur.filter((x) => x !== id) : [...cur, id]))
  return { open: new Set(open), toggle }
}

/** Thu gọn sidebar: nhớ trên máy ở màn rộng; màn 768–1023px luôn khởi đầu thu gọn và mở rộng chỉ tạm. */
export function useSidebarCollapsed(compactDefault: boolean) {
  const narrow = useMedia(NARROW)
  const [stored, setStored] = useState<boolean | null>(() => {
    const v = read(COLLAPSED_KEY)
    return v === null ? null : v === '1'
  })
  const [tempExpanded, setTempExpanded] = useState(false)
  const collapsed = narrow ? !tempExpanded : (stored ?? compactDefault)

  const toggle = () => {
    if (narrow) return setTempExpanded((t) => !t)
    write(COLLAPSED_KEY, collapsed ? '0' : '1')
    setStored(!collapsed)
  }
  return { collapsed, toggle }
}
