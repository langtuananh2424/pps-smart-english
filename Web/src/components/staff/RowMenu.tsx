// Menu ⋯ của một dòng. Render qua portal để không bị bảng (overflow-hidden) cắt.
//   <RowMenu label="Thao tác đơn 12" items={[
//     { label: 'Xem', icon: staffIcon.preview, to: '/x' },
//     { label: 'Sửa', icon: staffIcon.edit, hint: 'E', onSelect: () => … },
//     { label: 'Xóa', icon: staffIcon.delete, danger: true, onSelect: () => setConfirm(row) },
//   ]} />
// Xóa/hành động nguy hiểm: onSelect chỉ mở bước xác nhận của trang, menu không tự xóa.
import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { Link } from 'react-router'
import { Icon } from '../Icon'
import { IconButton } from './Button'
import { staffIcon } from './icons'

export interface RowMenuItem {
  label: string
  icon?: string
  hint?: string
  to?: string
  state?: unknown
  onSelect?: () => void
  danger?: boolean
  disabled?: boolean // đang chạy lệnh: mục còn thấy nhưng không chọn được
}

const TABBABLE = 'a[href],button:not([disabled]),input:not([disabled]),select:not([disabled]),textarea:not([disabled]),[tabindex]:not([tabindex="-1"])'

const ITEM = 'flex min-h-11 w-full items-center gap-2 rounded-[8px] px-2 text-left text-[14px] focus-visible:bg-page focus-visible:outline-none hover:bg-page md:min-h-9'

const ITEM_PROMINENT = 'flex min-h-12 w-full items-center gap-3 rounded-[8px] px-2 py-1.5 text-left text-[15px] font-bold leading-snug focus-visible:bg-subtle focus-visible:outline-none hover:bg-subtle'

// prominent: chữ đậm, icon trên ô màu, nút ⋯ có viền; cho menu là nơi duy nhất chứa các thao tác chính.
export function RowMenu({ items, label = 'Thao tác', prominent = false }: { items: RowMenuItem[]; label?: string; prominent?: boolean }) {
  const width = prominent ? 288 : 224
  const [open, setOpen] = useState(false)
  const [pos, setPos] = useState({ top: 0, left: 0 })
  const btn = useRef<HTMLButtonElement>(null)
  const menu = useRef<HTMLDivElement>(null)

  const close = useCallback((refocus = true) => {
    setOpen(false)
    if (refocus) btn.current?.focus()
  }, [])

  // Đặt popover dưới nút, canh phải; lật lên trên nếu hết chỗ.
  useLayoutEffect(() => {
    if (!open || !btn.current || !menu.current) return
    const b = btn.current.getBoundingClientRect()
    const h = menu.current.offsetHeight
    const top = b.bottom + 4 + h > window.innerHeight ? Math.max(4, b.top - 4 - h) : b.bottom + 4
    setPos({ top, left: Math.max(4, b.right - width) })
    menu.current.querySelector<HTMLElement>('[role="menuitem"]')?.focus()
  }, [open, width])

  useEffect(() => {
    if (!open) return
    const onDown = (e: MouseEvent) => {
      const t = e.target as Node
      if (!menu.current?.contains(t) && !btn.current?.contains(t)) close(false)
    }
    const onAway = () => close(false)
    document.addEventListener('mousedown', onDown)
    window.addEventListener('scroll', onAway, true)
    window.addEventListener('resize', onAway)
    return () => {
      document.removeEventListener('mousedown', onDown)
      window.removeEventListener('scroll', onAway, true)
      window.removeEventListener('resize', onAway)
    }
  }, [open, close])

  const onKey = (e: React.KeyboardEvent) => {
    const els = [...(menu.current?.querySelectorAll<HTMLElement>('[role="menuitem"]') ?? [])]
    const i = els.indexOf(document.activeElement as HTMLElement)
    const go = (n: number) => {
      e.preventDefault()
      els[(n + els.length) % els.length]?.focus()
    }
    if (e.key === 'Escape') {
      e.preventDefault()
      close()
    } else if (e.key === 'Tab') {
      // Menu nằm ở cuối body: tự chuyển focus sang phần tử kế/trước nút ⋯ theo thứ tự tài liệu.
      e.preventDefault()
      const b = btn.current
      const all = [...document.querySelectorAll<HTMLElement>(TABBABLE)].filter((el) => !menu.current?.contains(el))
      const at = b ? all.indexOf(b) : -1
      const next = all[at + (e.shiftKey ? -1 : 1)]
      close()
      if (next && at >= 0) next.focus()
    } else if (e.key === 'ArrowDown') go(i + 1)
    else if (e.key === 'ArrowUp') go(i - 1)
    else if (e.key === 'Home') go(0)
    else if (e.key === 'End') go(els.length - 1)
  }

  return (
    <>
      <span
        className="inline-flex"
        onKeyDown={(e) => {
          if (e.key === 'ArrowDown' && !open) {
            e.preventDefault()
            setOpen(true)
          }
        }}
      >
        <IconButton
          ref={btn}
          aria-label={label}
          aria-haspopup="menu"
          aria-expanded={open}
          icon={staffIcon.dots}
          className={prominent ? 'border border-line-brand bg-surface text-brand-strong' : undefined}
          onClick={() => setOpen((o) => !o)}
        />
      </span>
      {open &&
        createPortal(
          <div
            ref={menu}
            role="menu"
            aria-label={label}
            onKeyDown={onKey}
            style={{ top: pos.top, left: pos.left, width }}
            className={`fixed z-[70] rounded-[12px] border bg-surface ${prominent ? 'flex flex-col gap-1 border-line-brand p-2 shadow-2xl' : 'shadow-edge-card border-line p-1'}`}
          >
            {items.map((it, i) => {
              const cls = `${prominent ? ITEM_PROMINENT : ITEM} ${it.danger ? 'text-danger-fg' : 'text-ink'}`
              const body = (
                <>
                  {it.icon &&
                    (prominent ? (
                      <span className="grid size-9 shrink-0 place-items-center rounded-[8px] bg-subtle text-brand-strong">
                        <Icon src={it.icon} size={20} />
                      </span>
                    ) : (
                      <Icon src={it.icon} size={16} />
                    ))}
                  <span className="flex-1">{it.label}</span>
                  {it.hint && <span className="text-[13px] text-ink-muted">{it.hint}</span>}
                </>
              )
              return (
                <div key={it.label}>
                  {it.danger && !items[i - 1]?.danger && i > 0 && <div role="separator" className="my-1 border-t border-line" />}
                  {it.to ? (
                    <Link role="menuitem" to={it.to} state={it.state} className={cls} onClick={() => close(false)}>
                      {body}
                    </Link>
                  ) : (
                    <button
                      type="button"
                      role="menuitem"
                      className={it.disabled ? `${cls} opacity-50` : cls}
                      aria-disabled={it.disabled || undefined}
                      onClick={() => {
                        if (it.disabled) return
                        close()
                        it.onSelect?.()
                      }}
                    >
                      {body}
                    </button>
                  )}
                </div>
              )
            })}
          </div>,
          document.body,
        )}
    </>
  )
}
