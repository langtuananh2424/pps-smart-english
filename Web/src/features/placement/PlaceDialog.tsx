import { useEffect, useRef, type ReactNode } from 'react'
import { trapTab, useDialogStack } from '../../lib/dialogStack'

interface Props {
  role?: 'dialog' | 'alertdialog'
  labelledBy: string
  locked?: boolean
  onClose: () => void
  children: ReactNode
}

// Hộp giữa màn, cuộn được, chữ giữa (mockup); Modal chung không cuộn nên không chứa được bảng số câu.
export function PlaceDialog({ role = 'dialog', labelledBy, locked, onClose, children }: Props) {
  const ref = useRef<HTMLDivElement>(null)
  const { isTop, claimEsc } = useDialogStack()
  // Đóng hộp thì trả focus về nút đã mở, trừ khi việc đóng hộp đã đưa focus đi nơi khác.
  useEffect(() => {
    const opener = document.activeElement
    return () => {
      if (document.activeElement === document.body && opener instanceof HTMLElement && opener.isConnected) opener.focus()
    }
  }, [])
  useEffect(() => {
    if (!ref.current?.contains(document.activeElement)) (ref.current?.querySelector<HTMLElement>('[data-autofocus]') ?? ref.current)?.focus()
    const onKey = (e: KeyboardEvent) => {
      if (isTop()) trapTab(e, ref.current)
      if (claimEsc(e) && !locked) onClose()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [locked, onClose])
  return (
    <div className="fixed inset-0 z-30 grid place-items-center bg-[#1f2433b3] p-4">
      <div ref={ref} tabIndex={-1} role={role} aria-modal="true" aria-labelledby={labelledBy} className="max-h-full w-full max-w-[520px] overflow-y-auto rounded-[26px] bg-surface p-6 text-center shadow-2xl outline-none">
        {children}
      </div>
    </div>
  )
}
