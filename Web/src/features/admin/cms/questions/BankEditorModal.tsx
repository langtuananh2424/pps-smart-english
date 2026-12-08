import { useCallback, useEffect, useRef, useState } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router'
import { Button } from '../../../../components/staff'
import { BankEditorPanel } from './BankEditorPage'
import { DirtyContext } from './dirty'

// Trạng thái popup nằm ở query string (mặc định ?bo=<bankId>) để gửi link và bấm Back được.
// Mở = push history; đóng = lùi lại nếu popup do ta mở, còn vào thẳng bằng link thì xóa param.
export function useBankModal(param = 'bo') {
  const [params, setParams] = useSearchParams()
  const navigate = useNavigate()
  const pushed = (useLocation().state as { bankModal?: boolean } | null)?.bankModal === true
  const open = useCallback(
    (id: number | string) => {
      const next = new URLSearchParams(params)
      next.set(param, String(id))
      navigate({ search: `?${next}` }, { state: { bankModal: true } })
    },
    [navigate, params, param],
  )
  const close = useCallback(() => {
    if (pushed) return navigate(-1)
    const next = new URLSearchParams(params)
    next.delete(param)
    setParams(next, { replace: true })
  }, [pushed, navigate, params, setParams, param])
  return { openId: params.get(param), open, close }
}

// Vỏ popup: Esc / bấm nền / × đều qua requestClose để chặn mất dữ liệu chưa lưu.
export function BankEditorModal({ bankId, onClose }: { bankId: string; onClose: () => void }) {
  const dialog = useRef<HTMLDivElement>(null)
  const dirty = useRef(new Set<string>())
  const [confirming, setConfirming] = useState(false)
  const report = useCallback((key: string, isDirty: boolean) => {
    if (isDirty) dirty.current.add(key)
    else dirty.current.delete(key)
  }, [])
  const requestClose = useCallback(() => (dirty.current.size ? setConfirming(true) : onClose()), [onClose])

  useEffect(() => {
    const opener = document.activeElement as HTMLElement | null
    dialog.current?.focus()
    return () => {
      if (opener?.isConnected) opener.focus()
    }
  }, [])

  // Bắt ở giai đoạn capture để popup này nuốt Esc, không đóng luôn popup bài giảng bên dưới.
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Tab') return trapTab(e, confirming ? dialog.current?.querySelector('[role="alertdialog"]') : dialog.current)
      if (e.key !== 'Escape' || (e.target as Element).closest?.('[role="menu"]')) return
      e.stopPropagation()
      if (confirming) setConfirming(false)
      else requestClose()
    }
    window.addEventListener('keydown', onKey, true)
    return () => window.removeEventListener('keydown', onKey, true)
  }, [confirming, requestClose])

  return (
    <div
      onMouseDown={(e) => {
        if (e.target === e.currentTarget && !confirming) requestClose()
      }}
      className="fixed inset-0 z-[60] flex items-center justify-center bg-ink/50 backdrop-blur-[2px] md:p-4"
    >
      <div
        ref={dialog}
        tabIndex={-1}
        role="dialog"
        aria-modal="true"
        aria-label="Soạn câu hỏi"
        className="relative flex h-full w-full flex-col bg-page outline-none md:h-auto md:max-h-[94dvh] md:w-[min(1440px,96vw)] md:rounded-[12px] md:border md:border-line md:shadow-2xl"
      >
        {/* Nằm ngoài vùng cuộn nên luôn ở góc phải trên. */}
        <button
          type="button"
          onClick={requestClose}
          aria-label="Đóng"
          className="absolute right-2 top-2 z-10 inline-flex size-11 items-center justify-center rounded-[8px] text-2xl font-bold text-ink-secondary hover:bg-muted md:right-3 md:top-3 md:size-9"
        >
          ×
        </button>
        <div className="min-h-0 flex-1 overflow-y-auto p-4 pr-14 md:p-6 md:pr-16">
          <DirtyContext.Provider value={report}>
            <BankEditorPanel bankId={bankId} inModal />
          </DirtyContext.Provider>
        </div>
        {confirming && (
          <div className="absolute inset-0 z-20 grid place-items-center bg-ink/40 p-4">
            <div role="alertdialog" aria-modal="true" aria-labelledby="bank-discard" className="flex w-full max-w-sm flex-col gap-4 rounded-[12px] bg-surface p-5 shadow-2xl">
              <h2 id="bank-discard" className="text-[16px] font-extrabold text-ink">
                Bỏ thay đổi chưa lưu?
              </h2>
              <div className="flex justify-end gap-3">
                <Button autoFocus onClick={() => setConfirming(false)}>
                  Ở lại
                </Button>
                <Button variant="danger" onClick={onClose}>
                  Bỏ thay đổi
                </Button>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}

const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [contenteditable="true"], [tabindex]:not([tabindex="-1"])'

// Giữ Tab trong lớp trên cùng: đi quá phần tử cuối thì quay về đầu và ngược lại.
function trapTab(e: KeyboardEvent, layer: Element | null | undefined) {
  if (!layer) return
  const items = [...layer.querySelectorAll<HTMLElement>(FOCUSABLE)].filter((el) => el.checkVisibility?.() ?? true)
  if (!items.length) return
  const first = items[0]
  const last = items[items.length - 1]
  const active = document.activeElement
  const inside = active instanceof Node && layer.contains(active)
  if (e.shiftKey && (!inside || active === first || active === layer)) {
    e.preventDefault()
    last.focus()
  } else if (!e.shiftKey && (!inside || active === last)) {
    e.preventDefault()
    first.focus()
  }
}
