// Popup soạn câu hỏi cần biết form nào đang có thay đổi chưa lưu; chế độ trang không có provider nên hook không làm gì.
import { createContext, useContext, useEffect, useRef } from 'react'

export type ReportDirty = (key: string, dirty: boolean) => void
export const DirtyContext = createContext<ReportDirty | null>(null)

// Báo "dirty" khi value khác lúc form mới mở. Trả markClean để gọi sau khi lưu xong (form giữ nguyên, không remount).
export function useDirtyReport(key: string, value: unknown) {
  const report = useContext(DirtyContext)
  const json = JSON.stringify(value)
  const latest = useRef(json)
  const base = useRef(json)
  latest.current = json
  const dirty = json !== base.current
  useEffect(() => {
    report?.(key, dirty)
  }, [report, key, dirty])
  useEffect(() => () => report?.(key, false), [report, key])
  return () => {
    base.current = latest.current
  }
}
