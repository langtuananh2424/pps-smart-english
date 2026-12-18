import { useEffect, useId, useRef, type ReactNode } from 'react'

const FOCUSABLE = 'a[href], button, input, select, textarea, summary, [tabindex]:not([tabindex="-1"])'

// Hộp thoại khu vận hành: lấy focus khi mở, Esc để đóng (trừ lúc đang gửi), trả focus về chỗ cũ khi đóng.
export function AdminDialog({
  title,
  subtitle,
  onClose,
  busy,
  children,
  wide,
  large,
  xwide,
}: {
  title: string
  subtitle?: ReactNode
  onClose: () => void
  busy?: boolean
  children: ReactNode
  wide?: boolean
  large?: boolean
  // Gần hết bề ngang màn hình, cho cửa sổ xem hai cột.
  xwide?: boolean
}) {
  const ref = useRef<HTMLDivElement>(null)
  const titleId = useId()

  useEffect(() => {
    const prev = document.activeElement as HTMLElement | null
    ref.current?.focus()
    return () => prev?.focus?.()
  }, [])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !busy) onClose()
      // Giữ Tab trong hộp thoại để không lọt ra trang nền (A11Y-08).
      if (e.key !== 'Tab' || !ref.current) return
      const items = [...ref.current.querySelectorAll<HTMLElement>(FOCUSABLE)].filter((el) => !el.hasAttribute('disabled') && el.getClientRects().length > 0)
      if (items.length === 0) return
      const first = items[0]
      const last = items[items.length - 1]
      const inside = ref.current.contains(document.activeElement)
      if (e.shiftKey && (!inside || document.activeElement === first || document.activeElement === ref.current)) {
        e.preventDefault()
        last.focus()
      } else if (!e.shiftKey && (!inside || document.activeElement === last)) {
        e.preventDefault()
        first.focus()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [busy, onClose])

  return (
    <div className="fixed inset-0 z-30 grid place-items-center overflow-y-auto bg-ink/50 p-4">
      <div
        ref={ref}
        tabIndex={-1}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        className={`flex w-full flex-col gap-4 rounded-[16px] border border-line bg-surface p-5 shadow-2xl outline-none md:p-6 ${xwide ? 'md:max-w-[94vw]' : large ? 'max-w-[1080px]' : wide ? 'max-w-2xl' : 'max-w-lg'}`}
      >
        <header className="flex items-start justify-between gap-3">
          <div className="flex min-w-0 flex-col gap-1">
            <h2 id={titleId} className="text-[18px] font-extrabold text-ink">
              {title}
            </h2>
            {subtitle && <div className="text-[13px] text-ink-secondary">{subtitle}</div>}
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={busy}
            aria-label="Đóng hộp thoại"
            className="inline-flex size-11 shrink-0 items-center justify-center rounded-[8px] text-xl font-bold text-ink-secondary hover:bg-page disabled:opacity-50 md:size-8"
          >
            ×
          </button>
        </header>
        {children}
      </div>
    </div>
  )
}

// Ô lỗi dưới trường nhập, gắn với aria-describedby của trường.
export const FieldError = ({ id, message }: { id: string; message?: string }) =>
  message ? (
    <p id={id} role="alert" className="text-xs font-bold text-danger-fg">
      {message}
    </p>
  ) : null

// Đóng hộp thoại đang có dữ liệu chưa lưu thì hỏi lại trước (STATE-07).
export const confirmDiscard = (dirty: boolean, message = 'Bỏ các thông tin vừa nhập? Những gì chưa lưu sẽ mất.') => !dirty || window.confirm(message)
