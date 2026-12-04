import { useLocation } from 'react-router'

// State gửi kèm khi mở màn làm bài từ trang danh sách để nút Quay lại về đúng trang này.
export function useFromHere() {
  const { pathname, search } = useLocation()
  return { from: pathname + search }
}

const FALLBACK = '/bai-tap'

// Đích "quay lại": trang danh sách đã mở màn làm bài (state.from); chỉ nhận đường dẫn nội bộ để tránh open redirect.
export function useBackTo() {
  const from = (useLocation().state as { from?: unknown } | null)?.from
  const ok = typeof from === 'string' && from.startsWith('/') && !from.startsWith('//') && !from.includes('\\')
  return ok ? { to: from, from, label: 'Quay lại' } : { to: FALLBACK, from: undefined, label: 'Về danh sách bài tập' }
}
