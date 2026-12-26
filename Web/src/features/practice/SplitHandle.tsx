import { useLayoutEffect, useRef, useState, type KeyboardEvent, type PointerEvent } from 'react'

const KEY = 'pps-split' // sở thích của máy, không gắn với bài làm
const MIN = 25
const MAX = 75
const MID = 50
const STEP = 5
const clamp = (n: number) => Math.round(Math.max(MIN, Math.min(MAX, n)))

function load() {
  try {
    const n = Number(localStorage.getItem(KEY) ?? MID)
    return Number.isFinite(n) ? clamp(n) : MID
  } catch {
    return MID
  }
}

// Lưới hai cột của khung cha; thanh kéo nằm giữa, rộng 16px.
export const splitCols = 'md:grid-cols-[minmax(0,calc(var(--split,50%)-8px))_16px_minmax(0,1fr)]'

// Thanh kéo đổi bề ngang bài đọc và câu hỏi: kéo, phím mũi tên, nhấp đúp để chia đều. Đặt --split thẳng lên khung cha nên kéo không vẽ lại đề.
export function SplitHandle({ className = '' }: { className?: string }) {
  const bar = useRef<HTMLDivElement>(null)
  const dragging = useRef(false)
  const [pct, setPct] = useState(load)
  useLayoutEffect(() => bar.current?.parentElement?.style.setProperty('--split', `${pct}%`), [pct])

  const save = (n: number) => { try { localStorage.setItem(KEY, String(n)) } catch { /* không lưu được */ } }
  const set = (n: number) => { setPct(n); save(n) }
  const at = (e: PointerEvent) => {
    const box = bar.current!.parentElement!
    const pad = getComputedStyle(box)
    const left = box.getBoundingClientRect().left + parseFloat(pad.paddingLeft || '0')
    const width = box.clientWidth - parseFloat(pad.paddingLeft || '0') - parseFloat(pad.paddingRight || '0')
    return width > 0 ? clamp(((e.clientX - left) / width) * 100) : pct
  }
  const stop = () => {
    if (dragging.current) save(pct)
    dragging.current = false
  }
  const onKey = (e: KeyboardEvent) => {
    const next = { ArrowLeft: pct - STEP, ArrowRight: pct + STEP, Home: MIN, End: MAX }[e.key]
    if (next == null) return
    e.preventDefault()
    e.stopPropagation() // mũi tên không chuyển câu
    set(clamp(next))
  }
  return (
    <div
      ref={bar}
      role="separator"
      aria-orientation="vertical"
      aria-label="Đổi độ rộng bài đọc"
      aria-valuemin={MIN}
      aria-valuemax={MAX}
      aria-valuenow={pct}
      tabIndex={0}
      title="Kéo để đổi độ rộng, nhấp đúp để chia đều"
      onPointerDown={(e) => {
        if (e.button !== 0) return
        e.preventDefault() // không bôi đen chữ khi kéo
        dragging.current = true
        e.currentTarget.setPointerCapture?.(e.pointerId)
      }}
      onPointerMove={(e) => { if (dragging.current) setPct(at(e)) }}
      onPointerUp={stop}
      onPointerCancel={stop}
      onDoubleClick={() => set(MID)}
      onKeyDown={onKey}
      className={`group hidden cursor-col-resize touch-none select-none place-items-center rounded-full outline-none focus-visible:ring-2 focus-visible:ring-brand md:grid ${className}`}
    >
      <span aria-hidden className="h-16 w-1.5 rounded-full bg-ink-secondary opacity-40 transition-opacity group-hover:opacity-90 group-focus-visible:opacity-90" />
    </div>
  )
}
