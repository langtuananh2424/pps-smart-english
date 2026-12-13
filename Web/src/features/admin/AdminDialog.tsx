import { useEffect, useId, useRef, type ReactNode } from 'react'

// Hộp thoại khu vận hành: lấy focus khi mở, Esc để đóng (trừ lúc đang gửi), trả focus về chỗ cũ khi đóng.
export function AdminDialog({
  title,
  subtitle,
  onClose,
  busy,
  children,
  wide,
}: {
  title: string
  subtitle?: ReactNode
  onClose: () => void
  busy?: boolean
  children: ReactNode
  wide?: boolean
}) {
  const ref = useRef<HTMLDivElement>(null)
  const titleId = useId()

  useEffect(() => {
    const prev = document.activeElement as HTMLElement | null
    ref.current?.focus()
    return () => prev?.focus?.()
  }, [])

  useEffect(() => {
    const esc = (e: KeyboardEvent) => e.key === 'Escape' && !busy && onClose()
    window.addEventListener('keydown', esc)
    return () => window.removeEventListener('keydown', esc)
  }, [busy, onClose])

  return (
    <div className="fixed inset-0 z-30 grid place-items-center overflow-y-auto bg-ink/50 p-4">
      <div
        ref={ref}
        tabIndex={-1}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        className={`flex w-full flex-col gap-4 rounded-[12px] bg-surface p-5 outline-none md:p-6 ${wide ? 'max-w-2xl' : 'max-w-lg'}`}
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
