import { useLayoutEffect, useRef, useState } from 'react'
import { PickSelect, pickOptions, type PickOption } from '../layout/controls'
import { popBounce, slidePop } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, Question, QuestionProps } from '../types'
import { TypedField } from './FillText'
import { answerResult, answerResultRing, panel, panelTitle } from './ui'

// D-202: một dạng GAP_FILL, mỗi chỗ trống có mode riêng. Cách A: payload.gaps (nhiều chỗ trong đoạn văn, đáp án {gaps:{id:chữ}}).
// Cách B: payload.slot (một ô trong bố cục nhóm, đáp án {value}). BANK/SELECT lưu id lựa chọn, không lưu chữ.
export type GapMode = 'TYPE' | 'SELECT' | 'BANK'
export interface Gap { id: string; mode: GapMode; maxWords?: number; options?: PickOption[]; label?: string }

type Gaps = Record<string, string>
const gapsOf = (v: Answer | undefined) => (v?.gaps ?? {}) as Gaps

export const gapsOfQuestion = (q: Pick<Question, 'payload'>): Gap[] => (q.payload?.gaps ?? []) as Gap[]
export const isSlotQuestion = (q: Pick<Question, 'payload'>) => typeof q.payload?.slot === 'string'
export const slotMode = (q: Pick<Question, 'payload'>): GapMode => (q.payload?.mode ?? 'TYPE') as GapMode
export const isDictation = (q: Pick<Question, 'variant'>) => q.variant === 'DICTATION'
// Một chỗ trống gõ chữ không có text: đề của câu chính là câu có chỗ trống.
export const isSingleTyped = (q: Question) => !isSlotQuestion(q) && !q.payload?.text && gapsOfQuestion(q).length === 1 && gapsOfQuestion(q)[0].mode === 'TYPE'

export const gapFillAnswered = (v: Answer | undefined) =>
  typeof v?.value === 'string' ? v.value.trim() !== '' : Object.values(gapsOf(v)).some((s) => s && s.trim())

const chip = 'inline-flex min-h-12 items-center md:min-h-10 rounded-[12px] px-4 py-1.5 text-[15px] font-bold text-ink motion-safe:transition-[transform,colors,opacity] motion-safe:active:scale-95 disabled:opacity-60'
const PLACEHOLDER = /(\{[^}]+\})/g

export function GapFill(props: QuestionProps) {
  const { question, value, onChange, disabled, inlinePrompt, layout } = props
  if (isSlotQuestion(question)) {
    const v = typeof value?.value === 'string' ? value.value : ''
    const set = (s: string | undefined) => onChange(s && s.trim() ? { value: s } : undefined)
    const mode = slotMode(question)
    if (mode === 'TYPE') {
      return <TypedField question={question} text={v} onText={set} max={question.payload?.maxWords} dropPunct={isDictation(question)} multiline={isDictation(question)} disabled={disabled} inlinePrompt={inlinePrompt} />
    }
    const options = mode === 'SELECT' ? ((question.payload?.options ?? []) as PickOption[]) : pickOptions(layout)
    if (options.length === 0) return <p className="text-sm font-semibold text-ink-secondary">Thiếu danh sách lựa chọn.</p>
    return <PickSelect label="Chọn đáp án" value={v || undefined} options={options} disabled={disabled} onChange={set} />
  }

  const gaps = gapsOfQuestion(question)
  if (isSingleTyped(question)) {
    const id = gaps[0].id
    const text = gapsOf(value)[id] ?? ''
    return (
      <TypedField
        question={question}
        text={text}
        onText={(s) => onChange(s.trim() ? { gaps: { [id]: s } } : undefined)}
        max={gaps[0].maxWords}
        dropPunct={isDictation(question)}
        multiline={isDictation(question)}
        disabled={disabled}
        inlinePrompt={inlinePrompt}
      />
    )
  }
  return <GapText question={question} gaps={gaps} value={value} onChange={onChange} disabled={disabled} />
}

// Đoạn văn có chỗ trống: gõ chữ, chọn trong danh sách hoặc chạm từ trong hộp từ (mặc định điền vào ô trống đầu tiên).
function GapText({ question, gaps, value, onChange, disabled }: { question: Question; gaps: Gap[]; value: Answer | undefined; onChange: QuestionProps['onChange']; disabled?: boolean }) {
  const sfx = useSfx()
  const answers = gapsOf(value)
  const raw = String(question.payload?.text ?? `{${gaps[0]?.id ?? '1'}}`)
  const bank = question.payload?.bank as { words: PickOption[]; reuse?: boolean } | undefined
  const bankIds = gaps.filter((g) => g.mode === 'BANK').map((g) => g.id)
  const used = new Set(bankIds.map((id) => answers[id]).filter(Boolean))
  const [selected, setSelected] = useState<string | null>(null)
  const firstEmpty = bankIds.find((id) => !answers[id]) ?? bankIds[0]
  const active = selected && bankIds.includes(selected) ? selected : firstEmpty
  const slotRefs = useRef<Record<string, HTMLButtonElement | null>>({})
  const lastFilled = useRef<string | null>(null)
  useLayoutEffect(() => {
    if (lastFilled.current) {
      slidePop(slotRefs.current[lastFilled.current], 6)
      lastFilled.current = null
    }
  }, [value])

  const emit = (next: Gaps) => onChange(Object.values(next).some((s) => s && s.trim()) ? { gaps: next } : undefined)
  const set = (id: string, v: string | undefined) => {
    const next = { ...answers }
    if (v) next[id] = v
    else delete next[id]
    emit(next)
  }
  const pickWord = (wordId: string) => {
    if (!active) return
    sfx('pop')
    lastFilled.current = active
    const next = { ...answers, [active]: wordId }
    setSelected(bankIds.find((id) => id !== active && !next[id]) ?? null)
    emit(next)
  }
  const textOf = (id: string) => bank?.words.find((w) => w.id === id)?.text ?? id

  const render = (g: Gap, key: string) => {
    const label = g.label ?? `Chỗ trống ${g.id}`
    const val = answers[g.id] ?? ''
    if (g.mode === 'SELECT') {
      return <span key={key} className="mx-1 my-0.5 inline-block align-baseline"><PickSelect compact label={label} value={val || undefined} options={g.options ?? []} disabled={disabled} onChange={(v) => set(g.id, v)} /></span>
    }
    if (g.mode === 'BANK') {
      const isActive = !disabled && !val && active === g.id
      return val ? (
        <button
          key={key}
          ref={(el) => { slotRefs.current[g.id] = el }}
          type="button"
          disabled={disabled}
          aria-label={`Bỏ từ ${textOf(val)} ở ${label.toLowerCase()}`}
          onClick={() => { sfx('pop'); setSelected(g.id); set(g.id, undefined) }}
          className={`${chip} mx-1 my-0.5 min-w-[108px] justify-center border-[1.5px] border-line-brand bg-surface align-baseline shadow-sm ${answerResultRing}`}
        >
          {textOf(val)}
        </button>
      ) : (
        <button
          key={key}
          type="button"
          disabled={disabled}
          aria-label={label}
          aria-pressed={isActive}
          onClick={() => { sfx('pop'); setSelected(g.id) }}
          className={`mx-1 my-0.5 inline-flex h-11 min-w-[108px] items-center justify-center rounded-[12px] border-2 border-dashed md:h-10 px-3 align-baseline text-sm font-bold transition-colors ${
            isActive ? 'border-brand bg-brand-soft text-brand-strong focus-halo-pulse' : 'border-line-input bg-muted text-ink-muted hover:border-line-brand'
          }`}
        >
          {isActive ? 'Chọn từ…' : ' '}
        </button>
      )
    }
    const chars = Math.max(12, Math.min(26, val.length + 3))
    return (
      <input
        key={key}
        value={val}
        disabled={disabled}
        maxLength={100}
        aria-label={label}
        placeholder="…"
        style={{ width: `${chars}ch` }}
        onChange={(e) => set(g.id, e.target.value)}
        className={`mx-1 my-0.5 inline-block h-11 rounded-[10px] md:h-10 border-[1.5px] border-line-input bg-input px-3 align-baseline text-center text-base font-bold text-ink outline-none placeholder:font-semibold placeholder:text-ink-muted focus:border-brand disabled:opacity-60 ${val.trim() ? answerResult : ''}`}
      />
    )
  }

  const paragraph = (
    <p className="text-lg font-semibold leading-[2.6] text-ink whitespace-pre-wrap">
      {raw.split(PLACEHOLDER).map((part, i) => {
        const m = /^\{([^}]+)\}$/.exec(part)
        const g = m && gaps.find((x) => x.id === m[1])
        return g ? render(g, `g-${g.id}-${i}`) : <span key={`t-${i}`}>{part}</span>
      })}
    </p>
  )
  if (!bank) return <div className="flex flex-col gap-4">{paragraph}</div>
  return (
    <div className="flex flex-col gap-4">
      <section aria-label="Đoạn văn cần điền" className={panel}>
        {paragraph}
        <p className="text-sm text-ink-secondary">Chạm từ bên dưới để điền, chạm từ đã điền để gỡ.</p>
      </section>
      <section aria-label="Hộp từ" className={panel}>
        <h3 className={panelTitle}>Hộp từ</h3>
        <div className="flex flex-wrap gap-2.5">
          {bank.words.map((w) => {
            const locked = !bank.reuse && used.has(w.id)
            return (
              <button
                key={w.id}
                type="button"
                disabled={disabled || locked}
                onClick={(e) => { popBounce(e.currentTarget); pickWord(w.id) }}
                className={`${chip} ${locked ? 'border-[1.5px] border-dashed border-line bg-muted/60 text-transparent shadow-none !opacity-45 select-none' : 'border-[1.5px] border-line bg-surface shadow-sm hover:border-brand'}`}
              >
                {w.text}
              </button>
            )
          })}
        </div>
      </section>
    </div>
  )
}
