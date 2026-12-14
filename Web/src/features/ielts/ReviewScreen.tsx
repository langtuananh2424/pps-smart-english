import { useEffect, useRef, type KeyboardEvent } from 'react'
import type { Bank } from '../practice/types'
import { partLabel, type NavState } from './parts'
import type { Part } from './types'
import { LAND, useMedia } from './useMedia'

interface Props {
  skill: Bank['skill']
  parts: Part[]
  states: Record<number, NavState>
  onBack: () => void
  onGo: (questionId: number) => void
  onConfirm: () => void
}

const tone: Record<NavState, string> = {
  answered: 'bg-brand-soft border-line-brand',
  flagged: 'bg-amber-100 border-amber-400',
  empty: 'bg-surface border-line',
}

// Figma 00.02 · Xem lại trước khi nộp: chọn số câu để quay lại bài làm, "Xác nhận nộp" mở hộp xác nhận kết thúc.
// Điện thoại ngang: popup nhỏ "Làm tiếp / Nộp bài" (Figma 283:5899).
export function ReviewScreen({ skill, parts, states, onBack, onGo, onConfirm }: Props) {
  const all = parts.flatMap((p) => p.questions)
  const count = (s: NavState) => all.filter((q) => states[q.id] === s).length
  const land = useMedia(LAND)
  const title = useRef<HTMLHeadingElement>(null)
  const box = useRef<HTMLDivElement>(null)
  useEffect(() => { if (!land) title.current?.focus() }, [land]) // màn toàn trang: đưa focus vào tiêu đề
  // Popup: đóng thì trả focus về nút "Xem lại" ở thanh dưới (nút mở đã được dựng lại khi quay về bài)
  const close = () => { onBack(); requestAnimationFrame(() => document.getElementById('ielts-submit')?.focus()) }
  const trap = (e: KeyboardEvent) => {
    if (e.key === 'Escape') return close()
    if (e.key !== 'Tab') return
    const f = [...(box.current?.querySelectorAll<HTMLElement>('button:not([disabled])') ?? [])]
    if (!f.length) return
    const first = f[0], last = f[f.length - 1]
    if (!box.current?.contains(document.activeElement)) { e.preventDefault(); first.focus() }
    else if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus() }
    else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus() }
  }
  const nums = (size: string, labelBelow = false) => parts.map((p, i) => (
    <div key={p.key} className="flex flex-col gap-1.5">
      {!labelBelow && parts.length > 1 && <p className="text-xs font-extrabold text-ink-secondary">{partLabel(skill, i + 1)}</p>}
      <div className="flex flex-wrap gap-2">
        {p.questions.map((q, j) => (
          <button key={q.id} type="button" aria-label={`Câu ${p.first + j + 1}`} onClick={() => onGo(q.id)} className={`grid ${size} place-items-center rounded-[10px] border text-sm font-extrabold text-ink ${tone[states[q.id] ?? 'empty']}`}>
            {p.first + j + 1}
          </button>
        ))}
      </div>
      {labelBelow && parts.length > 1 && <p className="text-xs font-extrabold text-ink-secondary">{partLabel(skill, i + 1)}</p>}
    </div>
  ))
  const summary = <p className="text-sm font-semibold text-ink-secondary">{count('answered')} Đã trả lời · {count('flagged')} Xem lại · {count('empty')} Chưa trả lời</p>
  if (land) {
    return (
      <div className="fixed inset-0 z-30 grid place-items-center overflow-y-auto bg-ink/50 p-4" onKeyDown={trap}>
        <div ref={box} role="dialog" aria-modal="true" aria-labelledby="review-title" className="flex max-h-full w-full max-w-[420px] flex-col gap-3 overflow-y-auto rounded-lg bg-surface p-4">
          <div className="flex items-center justify-between gap-3">
            <h1 id="review-title" className="text-lg font-black text-ink">Xem lại trước khi nộp</h1>
            <button type="button" autoFocus aria-label="Đóng" onClick={close} className="grid size-11 place-items-center rounded-[12px] border border-line bg-surface font-extrabold text-brand-strong">×</button>
          </div>
          {nums('size-11', true)}
          {summary}
          <div className="flex justify-end gap-3">
            <button type="button" onClick={close} className="min-h-11 rounded-full border-[1.5px] border-line-input bg-surface px-5 text-base font-black text-ink shadow-edge-neutral">Làm tiếp</button>
            <button type="button" onClick={onConfirm} className="min-h-11 rounded-full bg-brand shadow-edge-primary disabled:shadow-none px-5 text-base font-black text-white">Nộp bài</button>
          </div>
        </div>
      </div>
    )
  }
  return (
    <div className="flex flex-1 flex-col bg-page px-4 pt-6 md:px-10">
      <button type="button" onClick={onBack} className="min-h-11 rounded-[12px] border border-line bg-surface px-3 text-sm font-extrabold text-brand-strong">‹ Quay lại bài</button>
      <h1 ref={title} tabIndex={-1} className="mt-5 text-3xl font-black text-ink outline-none">Xem lại trước khi nộp</h1>
      <p className="mt-2 font-semibold text-ink-secondary">Chọn câu để quay lại bài làm.</p>
      <section aria-label="Danh sách câu hỏi" className="mt-4 flex max-w-[520px] flex-col gap-3 rounded-lg border border-line bg-surface p-4">
        <h2 className="text-base font-black text-ink">Danh sách câu hỏi</h2>
        {nums('size-11')}
        {summary}
      </section>
      <div className="sticky bottom-[var(--tab-h,0px)] mt-auto flex justify-end rounded-lg border border-line bg-surface px-4 py-3 md:px-10">
        <button type="button" onClick={onConfirm} className="min-h-12 rounded-full bg-brand shadow-edge-primary disabled:shadow-none px-6 text-lg font-black text-white">Xác nhận nộp</button>
      </div>
    </div>
  )
}
