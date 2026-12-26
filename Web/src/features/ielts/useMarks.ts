import { useCallback, useState } from 'react'
import { parseMarkMap, type Marks } from '../practice/marks'

// Đánh dấu bài đọc theo lượt, theo nhóm câu: giữ khi tải lại trang, không gửi lên máy chủ (như useFlags).
export function useMarks(attemptId: number) {
  const key = `ielts:marks:${attemptId}`
  const [marks, setMarks] = useState<Record<string, Marks>>(() => {
    try {
      return parseMarkMap(JSON.parse(sessionStorage.getItem(key) ?? 'null'))
    } catch {
      return {}
    }
  })
  const setGroup = useCallback((groupId: number, m: Marks) => setMarks((prev) => {
    const next = { ...prev, [groupId]: m }
    try { sessionStorage.setItem(key, JSON.stringify(next)) } catch { /* bộ nhớ đầy hoặc bị chặn: bỏ qua */ }
    return next
  }), [key])
  const clearMarks = useCallback(() => { try { sessionStorage.removeItem(key) } catch { /* bỏ qua */ } }, [key])
  return { marks, setGroup, clearMarks }
}
