import { useQuery } from '@tanstack/react-query'
import { fetchForcedHints } from '../api'

// D-222: gợi ý Cam của bài Đọc khi làm lại; không gắn với câu nào. Lỗi tải thì bỏ qua, không chặn làm bài.
export function useForcedHints(attemptId: number, enabled: boolean) {
  const q = useQuery({ queryKey: ['attempt', attemptId, 'forced-hints'], queryFn: () => fetchForcedHints(attemptId), enabled, retry: false, staleTime: Infinity })
  return q.data ?? []
}
