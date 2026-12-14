import { useSyncExternalStore } from 'react'

const subscribe = (notify: () => void) => {
  window.addEventListener('online', notify)
  window.addEventListener('offline', notify)
  return () => {
    window.removeEventListener('online', notify)
    window.removeEventListener('offline', notify)
  }
}
const isOnline = () => navigator.onLine

export const useOnline = () => useSyncExternalStore(subscribe, isOnline, () => true)

// Màu nền cố định để chữ trắng luôn đọc được kể cả khi người dùng đổi màu chữ (settingsStore).
// Báo mất mạng ở mọi màn: thao tác lỗi lúc này không phải do người dùng; TanStack Query tự tải lại khi có mạng.
export function OfflineBanner() {
  const online = useOnline()
  return (
    <div role="status" aria-live="polite" className="pointer-events-none fixed inset-x-0 top-2 z-50 flex justify-center px-3">
      {!online && (
        <p className="pointer-events-auto rounded-full bg-[#1f2433] px-4 py-2 text-center text-sm font-extrabold text-white shadow-lg">
          Đang mất kết nối mạng. Dữ liệu sẽ tự cập nhật khi có mạng lại.
        </p>
      )}
    </div>
  )
}
