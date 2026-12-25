import { useRef, useState, type ReactNode } from 'react'

const LOW = 48
const HIGH = 88

// Điện thoại: khung câu hỏi ở dưới bài đọc, kéo hoặc bấm tay nắm để đổi cỡ. Máy tính là cột phải (CSS), không dựng lại DOM.
export function QuestionSheet({ children }: { children: ReactNode }) {
  const box = useRef<HTMLElement>(null)
  const [pct, setPct] = useState(LOW)
  const drag = useRef<{ y: number; h: number; total: number; moved: boolean } | null>(null)
  const expanded = pct > (LOW + HIGH) / 2
  return (
    <section
      ref={box}
      aria-label="Câu hỏi"
      style={{ '--h': `${pct}%` } as React.CSSProperties}
      className="relative flex h-[var(--h)] shrink-0 flex-col overflow-hidden rounded-t-[22px] bg-[var(--soft)] shadow-[0_-6px_22px_#1b3b4a40] md:h-auto md:min-h-0 md:rounded-[20px] md:bg-surface md:shadow-none"
    >
      <button
        type="button"
        aria-label="Kéo hoặc bấm để đổi cỡ khung câu hỏi"
        aria-expanded={expanded}
        onPointerDown={(e) => {
          const el = box.current!
          drag.current = { y: e.clientY, h: el.offsetHeight, total: el.parentElement!.offsetHeight, moved: false }
          e.currentTarget.setPointerCapture?.(e.pointerId)
        }}
        onPointerMove={(e) => {
          const d = drag.current
          if (!d || !d.total) return
          const dy = d.y - e.clientY
          if (Math.abs(dy) > 4) d.moved = true
          if (d.moved) setPct(Math.max(20, Math.min(92, ((d.h + dy) / d.total) * 100)))
        }}
        onPointerCancel={() => { drag.current = null }}
        onClick={(e) => {
          const dragged = drag.current?.moved && e.detail > 0
          drag.current = null
          if (!dragged) setPct(expanded ? LOW : HIGH)
        }}
        className="grid h-11 w-full shrink-0 touch-none place-items-center md:hidden"
      >
        <span aria-hidden className="h-1.5 w-14 rounded-full bg-[var(--c)] opacity-50" />
      </button>
      <div className="min-h-0 flex-1 overflow-y-auto px-4 pb-6 md:px-6 md:py-5">{children}</div>
    </section>
  )
}
