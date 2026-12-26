import { useCallback, useContext, useEffect, useRef } from 'react'
import { UNSAFE_DataRouterContext, useBlocker, type BlockerFunction } from 'react-router'
import { Modal } from './Modal'
import { pillNeutral, pillPrimary } from './questions/ui'

// Lượt làm của bài tập: nháp tự lưu lên máy chủ (useDraft, kể cả lúc rời màn) và lượt vẫn mở đến khi nộp (D-147).
export const KEEP_NOTE = 'Câu trả lời đã lưu nháp vẫn còn; lượt làm vẫn mở và bạn có thể làm tiếp sau.'
const CLOCK_NOTE = 'Đồng hồ vẫn chạy khi bạn rời đi.'

interface Props {
  // Hàm để đọc ref lúc điều hướng: nộp xong rồi chuyển sang kết quả thì không bị hỏi.
  active: boolean | (() => boolean)
  note?: string
  clock?: boolean // lượt có đồng hồ đang chạy
  title?: string // form khác bài làm (vd. cài đặt) đổi tiêu đề hộp hỏi
}

// Hỏi trước khi rời màn làm bài giữa chừng (điều hướng trong app và đóng/tải lại tab).
export function LeaveGuard(props: Props) {
  // useBlocker chỉ dùng được dưới data router (app thật); test dựng MemoryRouter thì bỏ qua.
  return useContext(UNSAFE_DataRouterContext) ? <Guard {...props} /> : null
}

function Guard({ active, note = KEEP_NOTE, clock, title = 'Thoát khi chưa nộp bài?' }: Props) {
  const on = useRef(active)
  on.current = active
  const isOn = useCallback(() => (typeof on.current === 'function' ? on.current() : on.current), [])
  const blocker = useBlocker(useCallback<BlockerFunction>(({ currentLocation, nextLocation }) => isOn() && currentLocation.pathname !== nextLocation.pathname, [isOn]))

  useEffect(() => {
    const warn = (e: BeforeUnloadEvent) => {
      if (!isOn()) return
      e.preventDefault()
      e.returnValue = ''
    }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [isOn])

  if (blocker.state !== 'blocked') return null
  return (
    <Modal title={title} onClose={blocker.reset}>
      <p className="mt-3 font-semibold text-ink-secondary">{note}{clock ? ` ${CLOCK_NOTE}` : ''}</p>
      <div className="mt-5 flex justify-end gap-3">
        <button type="button" data-autofocus onClick={blocker.reset} className={pillPrimary}>Ở lại</button>
        <button type="button" onClick={blocker.proceed} className={pillNeutral}>Thoát</button>
      </div>
    </Modal>
  )
}
