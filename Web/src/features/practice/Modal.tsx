import { useEffect, useRef, type ReactNode } from 'react'
import { trapTab, useDialogStack } from '../../lib/dialogStack'

// Hộp thoại giữa màn (Figma 04): Esc để đóng khi chưa khóa, focus vào hộp khi mở.
export function Modal({ title, locked, onClose, children }: { title: string; locked?: boolean; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDivElement>(null)
  const { isTop, claimEsc } = useDialogStack()
  useEffect(() => {
    // Chỉ chuyển focus vào hộp khi focus chưa ở trong (render lại không giành focus của ô đang gõ).
    if (!ref.current?.contains(document.activeElement)) (ref.current?.querySelector<HTMLElement>('[data-autofocus]') ?? ref.current)?.focus()
    const esc = (e: KeyboardEvent) => {
      if (isTop()) trapTab(e, ref.current)
      return claimEsc(e) && !locked && onClose()
    }
    window.addEventListener('keydown', esc)
    return () => window.removeEventListener('keydown', esc)
  }, [locked, onClose])
  return (
    <div className="fixed inset-0 z-30 grid place-items-center bg-black/50 p-4">
      <div ref={ref} tabIndex={-1} role="alertdialog" aria-modal="true" aria-labelledby="modal-title" className="w-full max-w-[456px] rounded-lg border border-line bg-surface p-6 shadow-2xl outline-none">
        <h2 id="modal-title" className="text-2xl font-black text-ink">{title}</h2>
        {children}
      </div>
    </div>
  )
}
