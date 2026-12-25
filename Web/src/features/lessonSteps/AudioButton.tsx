import { useState } from 'react'
import { btnNeutral } from '../lectures/ui'

// Không có âm thanh thì ẩn nút; phát lỗi thì báo để học viên bỏ qua câu cần nghe.
export function AudioButton({ url, label = 'Nghe' }: { url?: string | null; label?: string }) {
  const [failed, setFailed] = useState(false)
  if (!url) return null
  if (failed) return <span role="status" className="text-sm font-bold text-danger-fg">Không phát được âm thanh</span>
  return (
    <button type="button" className={`${btnNeutral} shrink-0 px-3`} onClick={() => void Promise.resolve(new Audio(url).play()).catch(() => setFailed(true))}>
      🔊 {label}
    </button>
  )
}
