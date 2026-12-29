import { useCallback, useEffect, useRef, useState } from 'react'
import { useDismiss } from '../practice/useDismiss'
import type { Bank } from '../practice/types'
import { partLabel, type NavState } from './parts'
import type { Part } from './types'
import { LAND, SMALL, useMedia } from './useMedia'

interface Props {
  skill: Bank['skill']
  parts: Part[]
  currentId: number
  states: Record<number, NavState>
  flaggedNow: boolean
  onGo: (questionId: number) => void
  onFlag: () => void
  onSubmit: () => void
  disabled: boolean
  partNo?: number // lượt chỉ chứa một phần: số thật của phần đó
  submitLabel?: string // Luyện ép nộp từng phần: "Nộp phần này"
}

const tone: Record<NavState, string> = {
  answered: 'bg-brand-soft text-ink',
  flagged: 'border-amber-400 bg-amber-100 text-ink',
  empty: 'bg-surface text-ink-secondary',
}
const arrow = 'grid size-11 shrink-0 place-items-center rounded-full text-base font-extrabold text-ink-secondary disabled:opacity-40'

// Thanh điều hướng câu (Figma 283:822): chỉ số câu của phần đang làm, chuyển phần bằng mũi tên;
// "Câu đã đánh dấu" mở danh sách câu đánh dấu và nút đánh dấu câu hiện tại; Nộp bài (mobile: Xem lại).
export function PartNav({ skill, parts, currentId, states, flaggedNow, onGo, onFlag, onSubmit, disabled, partNo, submitLabel }: Props) {
  const [open, setOpen] = useState(false)
  const small = useMedia(SMALL)
  const land = useMedia(LAND)
  const compact = small || land
  const root = useRef<HTMLDivElement>(null)
  const opener = useRef<HTMLButtonElement>(null)
  const close = useCallback(() => setOpen(false), [])
  useDismiss(open, close, root, opener)
  // Dãy số cuộn ngang: câu đang làm luôn nằm trong tầm nhìn
  const nums = useRef<HTMLDivElement>(null)
  useEffect(() => {
    nums.current?.querySelector('[aria-current]')?.scrollIntoView?.({ block: 'nearest', inline: 'nearest' })
  }, [currentId])
  const idx = Math.max(0, parts.findIndex((p) => p.questions.some((q) => q.id === currentId)))
  const part = parts[idx]
  const flagged = parts.flatMap((p) => p.questions.map((q, j) => ({ id: q.id, n: p.first + j + 1 }))).filter((x) => states[x.id] === 'flagged')
  const step = (to: number) => parts[to] && onGo(parts[to].questions[0].id)
  const goFlagged = (id: number) => { setOpen(false); onGo(id) }
  const current = part ? part.first + part.questions.findIndex((q) => q.id === currentId) + 1 : 0

  return (
    <nav aria-label="Điều hướng câu" className="sticky bottom-[var(--tab-h,0px)] z-10 mt-auto flex flex-wrap items-center justify-between gap-x-3 gap-y-1 rounded-lg border border-line bg-surface px-3 py-3 md:flex-nowrap md:px-7 land:static land:shrink-0 land:flex-nowrap land:py-0.5">
      {/* Điện thoại dọc: tên phần và nút ở hàng trên, dãy số chiếm trọn hàng dưới và cuộn ngang */}
      <div className="contents md:flex md:min-w-0 md:flex-1 md:items-center md:gap-2 land:flex land:min-w-0 land:flex-1 land:items-center land:gap-2">
        <div className="flex shrink-0 items-center gap-1">
        {parts.length > 1 && <button type="button" aria-label="Phần trước" disabled={disabled || idx === 0} onClick={() => step(idx - 1)} className={arrow}>‹</button>}
        <span className="shrink-0 text-xs font-extrabold text-ink-secondary">{partLabel(skill, partNo ?? idx + 1)}</span>
        {parts.length > 1 && <button type="button" aria-label="Phần sau" disabled={disabled || idx === parts.length - 1} onClick={() => step(idx + 1)} className={arrow}>›</button>}
        </div>
        <div ref={nums} className="order-last flex min-w-0 basis-full items-center gap-1.5 overflow-x-auto py-1 md:order-none md:basis-auto land:order-none land:basis-auto land:py-0">
          {part?.questions.map((q, j) => (
            <button
              key={q.id}
              type="button"
              disabled={disabled}
              aria-label={`Câu ${part.first + j + 1}`}
              aria-current={q.id === currentId ? 'step' : undefined}
              onClick={() => onGo(q.id)}
              className={`grid size-11 shrink-0 md:size-10 land:size-8 place-items-center rounded-[10px] border text-sm font-extrabold ${tone[states[q.id] ?? 'empty']} ${q.id === currentId ? 'border-2 border-brand' : 'border-line'}`}
            >
              {part.first + j + 1}
            </button>
          ))}
        </div>
      </div>
      <div className="flex shrink-0 items-center gap-2">
        <div ref={root} className="relative">
          <button ref={opener} type="button" aria-label="Câu đã đánh dấu" aria-expanded={open} disabled={disabled} onClick={() => setOpen((o) => !o)} className="min-h-11 min-w-11 land:min-h-9 rounded-full bg-amber-100 px-3 text-sm font-extrabold text-ink disabled:opacity-60">
            <span aria-hidden="true" className="md:hidden">⚑</span>
            <span aria-hidden="true" className="hidden md:inline">Câu đã đánh dấu</span>
            {flagged.length > 0 && <span aria-hidden="true"> · {flagged.length}</span>}
          </button>
          {open && (
            <div role="group" aria-label="Danh sách câu đã đánh dấu" className="absolute bottom-full right-0 mb-2 flex w-64 max-md:-right-16 land:right-0 flex-col gap-2 rounded-md border border-line bg-surface p-3 shadow-lg">
              <button type="button" aria-pressed={flaggedNow} onClick={onFlag} className="min-h-10 rounded-full bg-amber-100 px-3 text-sm font-extrabold text-ink">
                {flaggedNow ? `Bỏ đánh dấu câu ${current}` : `Đánh dấu câu ${current}`}
              </button>
              {flagged.length === 0 ? (
                <p role="status" className="text-sm font-semibold text-ink-secondary">Chưa có câu nào được đánh dấu.</p>
              ) : (
                <div className="flex flex-wrap gap-1.5">
                  {flagged.map((x) => (
                    <button key={x.id} type="button" aria-label={`Đến câu ${x.n}`} onClick={() => goFlagged(x.id)} className="grid size-9 place-items-center rounded-[10px] border border-amber-400 bg-amber-100 text-sm font-extrabold text-ink">{x.n}</button>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>
        <button id="ielts-submit" type="button" disabled={disabled} onClick={onSubmit} className="min-h-11 land:min-h-9 rounded-full bg-brand shadow-edge-primary disabled:shadow-none px-5 text-base font-black text-white disabled:opacity-45">
          {compact ? 'Xem lại' : (submitLabel ?? 'Nộp bài')}
        </button>
      </div>
    </nav>
  )
}
