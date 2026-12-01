import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router'
import cam from '../../assets/home/cam-kinh.png'
import { useGradedNotice } from '../notifications/api'
import { useUiSettings } from '../settings/settingsStore'
import { useCamMessages } from './api'

const KEY = 'cam-bubble-dismissed'
const SHOW_MS = 4000
const GAP_MS = 400

const read = () => {
  try {
    return sessionStorage.getItem(KEY) === '1'
  } catch {
    return false
  }
}
const write = (dismissed: boolean) => {
  try {
    if (dismissed) sessionStorage.setItem(KEY, '1')
    else sessionStorage.removeItem(KEY)
  } catch {
    /* sessionStorage có thể bị chặn; chỉ mất việc nhớ trong phiên */
  }
}

// Dưới lg mặc định thu gọn như Figma mobile; môi trường không có matchMedia coi như desktop.
const isDesktop = () => typeof matchMedia !== 'function' || matchMedia('(min-width: 1024px)').matches

// Bong bóng Cam góc dưới phải: tin nhắc nhở (không action) tự hiện rồi đóng lần lượt; tin có action để người dùng chủ động đóng.
export function CamBubble() {
  const { pathname } = useLocation()
  const { hideCamInPractice } = useUiSettings()
  const { data } = useCamMessages()
  // Có thông báo chấm xong chưa đọc thì GradedBubble (AppShell) đã hiện Cam ở góc này: nhường để không chồng và không nhắc trùng (D-149).
  const graded = useGradedNotice()
  const [open, setOpen] = useState(() => isDesktop() && !read())
  const [i, setI] = useState(0)
  const [waitingNext, setWaitingNext] = useState(false)
  const messages = data?.messages ?? []
  const idx = Math.min(i, Math.max(0, messages.length - 1))
  const msg = messages[idx]
  const hiddenForPractice =
    hideCamInPractice && (pathname.startsWith('/bai-giang/') || pathname.startsWith('/luyen-tap/') || pathname.startsWith('/bai-tap'))

  useEffect(() => {
    if (!open || !msg || msg.action || graded) return
    const t = setTimeout(() => {
      setOpen(false)
      if (idx + 1 < messages.length) {
        setWaitingNext(true)
      } else {
        write(true)
      }
    }, SHOW_MS)
    return () => clearTimeout(t)
  }, [open, idx, msg, messages.length, graded])

  useEffect(() => {
    if (!waitingNext) return
    const t = setTimeout(() => {
      setWaitingNext(false)
      setI((v) => v + 1)
      setOpen(true)
    }, GAP_MS)
    return () => clearTimeout(t)
  }, [waitingNext])

  if (messages.length === 0 || graded || hiddenForPractice) return null

  const dismiss = () => {
    setWaitingNext(false)
    setOpen(false)
    write(true)
  }

  const toggle = () => {
    if (open) {
      dismiss()
    } else {
      setWaitingNext(false)
      setI(0)
      write(false)
      setOpen(true)
    }
  }

  return (
    <div className="fixed bottom-20 right-3 z-20 flex max-w-[calc(100vw-2rem)] flex-col items-end gap-2 md:bottom-4 md:right-4">
      {open && (
        <section aria-label="Gợi ý từ Cam" className="w-[300px] max-w-full rounded-md border border-line-subtle bg-surface p-3 shadow-edge-card">
          <div className="flex items-center justify-between">
            <span className="text-[15px] font-extrabold text-brand-strong">Cam</span>
            {msg.action && (
              <button
                type="button"
                aria-label="Đóng gợi ý của Cam"
                onClick={dismiss}
                className="grid size-11 place-items-center rounded-sm bg-input text-[13px] font-extrabold text-ink"
              >
                ×
              </button>
            )}
          </div>
          <p className="text-sm font-semibold leading-5 text-ink">{msg.text}</p>
          {msg.action && (
            <Link to={msg.action.path} className="mt-2 inline-flex min-h-11 items-center text-sm font-extrabold text-brand-strong underline">
              {msg.action.label}
            </Link>
          )}
        </section>
      )}
      <button
        type="button"
        aria-label={open ? 'Ẩn gợi ý của Cam' : 'Mở gợi ý của Cam'}
        aria-expanded={open}
        onClick={toggle}
        className="size-[60px] overflow-hidden rounded-full border border-line bg-surface p-0.5 md:size-[76px]"
      >
        <img src={cam} alt="" className="size-full object-contain" />
      </button>
    </div>
  )
}
