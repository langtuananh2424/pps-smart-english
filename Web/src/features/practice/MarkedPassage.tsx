import { useEffect, useLayoutEffect, useRef, useState, type MouseEvent, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { covers, eraseMarks, hasMarks, NO_MARKS, paint, spanAt, spanOf, toggleMark, touches, type MarkKind, type Marks, type Span } from './marks'

interface Bar { span: Span; left: number; top: number; from: 'selection' | 'mark' }

const SETTLE_MS = 180 // chờ người dùng bôi xong, nhất là kéo hai đầu trên điện thoại
const BAR_H = 48
const BAR_W = { plain: 190, erase: 310 } // có thêm nút Bỏ đánh dấu thì rộng hơn
const button = 'min-h-11 whitespace-nowrap rounded-[10px] px-3 text-sm font-extrabold text-ink hover:bg-subtle focus-visible:outline-2 focus-visible:outline-brand aria-pressed:bg-subtle aria-pressed:text-brand-strong'

const isTouch = () => !!window.matchMedia?.('(pointer: coarse)').matches
const picked = (root: Element | null) => {
  const sel = window.getSelection()
  const range = sel && !sel.isCollapsed && sel.rangeCount ? sel.getRangeAt(0) : null
  const span = range && root?.contains(range.commonAncestorContainer) ? spanOf(root, range) : null
  return span && { span, rect: range!.getBoundingClientRect?.() }
}

// Máy tính: bôi đen rồi bấm chuột phải như thi IELTS trên máy. Màn chạm không có chuột phải: bôi xong là hiện thanh.
// Bấm vào chỗ đã đánh dấu thì sửa hoặc bỏ. html: đổi bài thì vẽ lại.
export function MarkedPassage({ marks, onMarks, html, children }: { marks: Marks; onMarks: (m: Marks) => void; html: string; children: ReactNode }) {
  const root = useRef<HTMLDivElement>(null)
  const toolbar = useRef<HTMLDivElement>(null)
  const [bar, setBar] = useState<Bar | null>(null)
  useLayoutEffect(() => { if (root.current) paint(root.current, marks) }, [marks, html])

  const live = useRef(marks)
  live.current = marks
  const clamp = (span: Span, left: number, top: number) => ({
    left: Math.max(8, Math.min(left, window.innerWidth - (touches(live.current, span) ? BAR_W.erase : BAR_W.plain) - 8)),
    top: Math.max(8, Math.min(top, window.innerHeight - BAR_H - 8)),
  })
  const place = (span: Span, r: Pick<DOMRect, 'top' | 'bottom' | 'left' | 'width'> = { top: 0, bottom: 0, left: 0, width: 0 }) => {
    // Điện thoại có menu chép của hệ điều hành ở phía trên vùng chọn nên thanh này nằm dưới.
    const touch = isTouch()
    const above = r.top - BAR_H - 8
    const below = r.bottom + (touch ? 32 : 8)
    const half = (touches(live.current, span) ? BAR_W.erase : BAR_W.plain) / 2
    return clamp(span, r.left + r.width / 2 - half, touch || above < 8 ? below : above)
  }

  useEffect(() => {
    let timer: ReturnType<typeof setTimeout> | undefined
    const read = () => {
      const p = picked(root.current)
      if (!p) return setBar((b) => (b?.from === 'mark' ? b : null))
      if (isTouch()) setBar({ span: p.span, from: 'selection', ...place(p.span, p.rect) })
    }
    const later = () => {
      clearTimeout(timer)
      timer = setTimeout(read, SETTLE_MS)
    }
    const onScroll = () => { setBar(null); later() }
    const onDown = (e: Event) => { if (!toolbar.current?.contains(e.target as Node)) setBar(null) }
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') setBar(null) }
    document.addEventListener('selectionchange', later)
    document.addEventListener('scroll', onScroll, true)
    document.addEventListener('pointerdown', onDown)
    document.addEventListener('keydown', onKey)
    return () => {
      clearTimeout(timer)
      document.removeEventListener('selectionchange', later)
      document.removeEventListener('scroll', onScroll, true)
      document.removeEventListener('pointerdown', onDown)
      document.removeEventListener('keydown', onKey)
    }
  }, [])

  const onClick = (e: MouseEvent) => {
    const el = (e.target as Element).closest<HTMLElement>('mark[data-mark]')
    const span = el && window.getSelection()?.isCollapsed !== false ? spanAt(marks, Number(el.dataset.mark)) : null
    if (span) setBar({ span, from: 'mark', ...place(span, el!.getBoundingClientRect()) })
  }
  const onContextMenu = (e: MouseEvent) => {
    if (isTouch()) return // nhấn giữ là thao tác bôi chữ của máy
    const p = picked(root.current)
    const el = (e.target as Element).closest<HTMLElement>('mark[data-mark]')
    const span = p?.span ?? (el && spanAt(marks, Number(el.dataset.mark)))
    if (!span) return // không có gì để đánh dấu: giữ menu của trình duyệt
    e.preventDefault()
    // Phím menu trên bàn phím không có tọa độ chuột
    const at = e.clientX || e.clientY ? clamp(span, e.clientX + 4, e.clientY + 8) : place(span, p?.rect ?? el?.getBoundingClientRect())
    setBar({ span, from: p ? 'selection' : 'mark', ...at })
    requestAnimationFrame(() => toolbar.current?.querySelector('button')?.focus({ preventScroll: true }))
  }
  const change = (next: Marks) => {
    onMarks(next)
    window.getSelection()?.removeAllRanges()
    setBar(null)
  }
  const kindButton = (kind: MarkKind, label: string, sample: string) => (
    <button type="button" aria-pressed={covers(marks[kind], bar!.span)} onClick={() => change(toggleMark(marks, kind, bar!.span))} className={button}>
      <span className={sample}>{label}</span>
    </button>
  )

  return (
    <>
      <div className="flex min-h-11 items-center justify-between gap-3 text-sm font-semibold text-ink-secondary">
        <p>{isTouch() ? 'Bôi đen chữ để đánh dấu.' : 'Bôi đen chữ, bấm chuột phải để đánh dấu.'}</p>
        {hasMarks(marks) && <button type="button" onClick={() => change(NO_MARKS)} className="min-h-11 shrink-0 font-extrabold text-brand-strong underline underline-offset-4">Xóa hết</button>}
      </div>
      <div ref={root} onClick={onClick} onContextMenu={onContextMenu} className="flex flex-col gap-3">{children}</div>
      {bar && createPortal(
        <div
          ref={toolbar}
          role="toolbar"
          aria-label="Đánh dấu bài đọc"
          style={{ left: bar.left, top: bar.top, maxWidth: 'calc(100vw - 16px)' }}
          onPointerDown={(e) => e.preventDefault()} // giữ vùng đang bôi
          onMouseDown={(e) => e.preventDefault()}
          className="fixed z-50 flex items-center gap-0.5 rounded-[14px] border border-line bg-surface p-0.5 shadow-lg"
        >
          {kindButton('hl', 'Tô vàng', 'rounded-[3px] bg-[#ffe680] px-1 text-[#1f2433]')}
          {kindButton('ul', 'Gạch chân', 'underline decoration-brand-strong decoration-2 underline-offset-4')}
          {touches(marks, bar.span) && <button type="button" onClick={() => change(eraseMarks(marks, bar.span))} className={button}>Bỏ đánh dấu</button>}
        </div>,
        document.body,
      )}
    </>
  )
}
