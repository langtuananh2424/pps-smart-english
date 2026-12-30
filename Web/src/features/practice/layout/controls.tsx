import { DropdownSelect } from '../../../components/DropdownSelect'
import { useId } from 'react'
import { popBounce } from '../motionFx'
import { QuestionFeedbackMotion, type QuestionFeedbackEvent } from '../QuestionFeedback'
import { wordCount } from '../questions/FillText'
import { isDictation, slotMode } from '../questions/GapFill'
import { answerResult, field } from '../questions/ui'
import { useSfx } from '../sfx'
import type { Answer, Answers, CheckState, GroupLayout, Question } from '../types'

// Một câu gắn vào bố cục: n là số thứ tự hiển thị (toàn bài ở khung IELTS, trong bộ ở màn luyện tập).
export interface LayoutItem {
  question: Question
  n: number
  disabled?: boolean
  flagged?: boolean
  checkState?: CheckState
  checkEvent?: QuestionFeedbackEvent
  celebrate?: boolean
}
export const slotOf = (q: Question) => String(q.payload?.slot ?? '')

export interface PickOption { id: string; text: string }

// Lựa chọn của câu chọn từ bố cục nhóm: A–H, i–x, từ trong hộp, điểm A–F trên bản đồ.
export function pickOptions(layout?: GroupLayout | null): PickOption[] {
  if (!layout) return []
  if (layout.kind === 'OPTIONS') return layout.options.map((o) => ({ id: o.id, text: `${o.id}. ${o.text}` }))
  if (layout.kind === 'TEXT') return layout.bank?.words ?? []
  if (layout.kind === 'MAP') return layout.points.map((o) => ({ id: o.id, text: o.id }))
  return []
}

const cellCls = 'h-11 w-32 min-w-0 max-w-full rounded-sm border-[1.5px] border-line-input bg-input px-2.5 text-base md:h-9 md:text-[15px] land:text-base font-semibold text-ink outline-none focus:border-brand focus-halo-on disabled:opacity-60 aria-[invalid=true]:border-red-500'

// codes: chỉ hiện mã (i, ii, A, B), dùng khi danh sách đầy đủ đã in ở đầu nhóm.
export function PickSelect({ label, value, options, disabled, compact, codes, onChange }: { label: string; value?: string; options: PickOption[]; disabled?: boolean; compact?: boolean; codes?: boolean; onChange: (v: string | undefined) => void }) {
  const sfx = useSfx()
  if (compact) {
    return (
      <DropdownSelect aria-label={label} value={value ?? ''} disabled={disabled} onChange={(e) => { sfx('pop'); onChange(e.target.value || undefined) }} className={`${cellCls} ${value ? answerResult : ''}`}>
        <option value="">Chọn…</option>
        {options.map((o) => (
          <option key={o.id} value={o.id}>{o.text}</option>
        ))}
      </DropdownSelect>
    )
  }
  return (
    <div role="radiogroup" aria-label={label} className="flex flex-wrap gap-2">
      {options.map((o) => {
        const active = value === o.id
        return (
          <button
            key={o.id}
            type="button"
            role="radio"
            aria-checked={active}
            aria-label={codes ? o.text : undefined}
            title={codes ? o.text : undefined}
            disabled={disabled}
            onClick={(e) => {
              sfx('pop')
              popBounce(e.currentTarget)
              onChange(active ? undefined : o.id)
            }}
            className={`min-h-11 rounded-[12px] border-[1.5px] py-2 ${codes ? 'min-w-11 px-3 text-center' : 'px-4 text-left'} text-[15px] font-bold text-ink motion-safe:transition-[transform,colors] motion-safe:active:scale-95 disabled:opacity-60 ${
              active ? `border-brand bg-subtle shadow-sm ${answerResult}` : 'border-line bg-surface hover:border-line-brand'
            }`}
          >
            {codes ? o.id : o.text}
          </button>
        )
      })}
    </div>
  )
}

interface CellProps {
  item: LayoutItem
  layout: GroupLayout
  answers: Answers
  onChange: (id: number, v: Answer | undefined) => void
  onFocus?: (id: number) => void
  anchor?: (id: number) => string
  activeSlot?: boolean
  onSelectSlot?: (id: number) => void
}

// Ô của một câu trong bố cục: số câu + ô nhập (hoặc ô chạm từ ở hộp từ). Nhãn "Câu N" cho trình đọc màn hình.
export function SlotCell({ item, layout, answers, onChange, onFocus, anchor, activeSlot, onSelectSlot }: CellProps) {
  const sfx = useSfx()
  const q = item.question
  const label = `Câu ${item.n}`
  const hint = useId()
  const mode = slotMode(q)
  const text = String(answers[q.id]?.value ?? '')
  const wordText = mode === 'BANK' && text ? (pickOptions(layout).find((w) => w.id === text)?.text ?? text) : undefined
  const max = q.payload?.maxWords as number | undefined
  const over = max != null && wordCount(text, isDictation(q)) > max
  const feedback = item.checkState ? (item.checkState.correct ? 'correct' : 'incorrect') : undefined
  const body =
    mode === 'SELECT' ? (
      <PickSelect compact label={label} value={text || undefined} options={(q.payload?.options ?? []) as PickOption[]} disabled={item.disabled} onChange={(v) => onChange(q.id, v ? { value: v } : undefined)} />
    ) : mode === 'BANK' ? (
      wordText ? (
        <button
          type="button"
          aria-label={`${label}: bỏ từ ${wordText}`}
          disabled={item.disabled}
          onClick={(e) => {
            sfx('pop')
            popBounce(e.currentTarget)
            onChange(q.id, undefined)
            onSelectSlot?.(q.id)
          }}
          className={`inline-flex h-11 min-w-[100px] items-center justify-center rounded-[10px] border-[1.5px] md:h-9 border-line-brand bg-surface px-3 text-[15px] font-bold text-ink shadow-sm motion-safe:transition-transform motion-safe:active:scale-95 disabled:opacity-60 ${answerResult}`}
        >
          {wordText}
        </button>
      ) : (
        <button
          type="button"
          aria-label={label}
          aria-pressed={!!activeSlot}
          disabled={item.disabled}
          onClick={() => {
            sfx('pop')
            onSelectSlot?.(q.id)
          }}
          className={`inline-flex h-11 min-w-[100px] items-center justify-center rounded-[10px] border-2 md:h-9 border-dashed px-3 text-xs font-bold transition-colors disabled:opacity-60 ${
            activeSlot ? 'border-brand bg-brand-soft text-brand-strong focus-halo-pulse' : 'border-line-input bg-muted text-ink-muted hover:border-line-brand'
          }`}
        >
          {activeSlot ? 'Chọn từ…' : ' '}
        </button>
      )
    ) : (
      <input aria-label={label} aria-invalid={over || undefined} aria-describedby={max != null ? hint : undefined} value={text} disabled={item.disabled} maxLength={200} onChange={(e) => onChange(q.id, e.target.value.trim() ? { value: e.target.value } : undefined)} className={`${cellCls} ${text.trim() ? answerResult : ''}`} />
    )
  return (
    <span id={anchor?.(q.id)} data-check-result={feedback} onFocusCapture={() => onFocus?.(q.id)} onPointerDown={() => onFocus?.(q.id)} className={`group/question relative inline-flex max-w-full items-center gap-1 align-middle ${item.flagged ? 'rounded-sm ring-2 ring-amber-400' : ''}`}>
      <span aria-hidden className="grid size-6 shrink-0 place-items-center rounded-sm bg-subtle text-xs font-extrabold text-brand-strong">{item.n}</span>
      {body}
      {max != null && <span id={hint} className={`sr-only`}>Tối đa {max} từ</span>}
      <QuestionFeedbackMotion event={item.checkEvent} celebrate={!!item.celebrate} />
    </span>
  )
}
