import { useLayoutEffect, useRef, useState } from 'react'
import { popBounce, slidePop } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, QuestionProps } from '../types'
import { answerResultRing, panel, panelTitle } from './ui'

type Blanks = Record<string, string>
const blanksOf = (v: Answer | undefined) => (v?.blanks ?? {}) as Blanks

export const wordBankAnswered = (v: Answer | undefined) => Object.values(blanksOf(v)).some((s) => s)

const chip = 'inline-flex min-h-10 items-center rounded-[12px] px-4 py-1.5 text-[15px] font-bold text-ink motion-safe:transition-[transform,colors,opacity] motion-safe:active:scale-95 disabled:opacity-60'

// Đoạn văn có chỗ trống inline: chạm chỗ trống để chọn vị trí (mặc định là ô trống đầu tiên), chạm từ ở Hộp từ để điền, chạm từ đã điền để gỡ.
export function WordBank({ question, value, onChange, disabled }: QuestionProps) {
  const sfx = useSfx()
  const { text, blanks: ids, words, allowReuse } = question.payload as {
    text: string; blanks: string[]; words: string[]; allowReuse?: boolean
  }
  const blanks = blanksOf(value)
  const used = new Set(Object.values(blanks).filter(Boolean))
  const firstEmpty = ids.find((id) => !blanks[id]) ?? ids[0]
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const activeId = selectedId && ids.includes(selectedId) ? selectedId : firstEmpty

  const slotRefs = useRef<Record<string, HTMLButtonElement | null>>({})
  const lastFilled = useRef<string | null>(null)
  useLayoutEffect(() => {
    if (lastFilled.current) {
      slidePop(slotRefs.current[lastFilled.current], 6)
      lastFilled.current = null
    }
  }, [value])

  const emit = (next: Blanks) => {
    sfx('pop')
    onChange(Object.values(next).some((s) => s) ? { blanks: next } : undefined)
  }

  const pickWord = (w: string) => {
    const target = activeId
    if (!target) return
    lastFilled.current = target
    const next = { ...blanks, [target]: w }
    const nextEmpty = ids.find((id) => id !== target && !next[id])
    setSelectedId(nextEmpty ?? null)
    emit(next)
  }

  const clearBlank = (id: string) => {
    const next = { ...blanks }
    delete next[id]
    setSelectedId(id)
    emit(next)
  }

  const parts = String(text ?? '').split(/(\{[^}]+\})/g)

  return (
    <div className="flex flex-col gap-4">
      <section aria-label="Đoạn văn cần điền" className={panel}>
        <p className="text-lg font-semibold leading-[2.6] text-ink whitespace-pre-wrap">
          {parts.map((part, i) => {
            const m = /^\{([^}]+)\}$/.exec(part)
            if (!m) return <span key={`t-${i}`}>{part}</span>
            const id = m[1]
            const val = blanks[id]
            const isActive = !disabled && !val && activeId === id
            return val ? (
              <button
                key={`b-${id}-${i}`}
                ref={(el) => { slotRefs.current[id] = el }}
                type="button"
                disabled={disabled}
                aria-label={`Bỏ từ ${val} ở chỗ trống ${id}`}
                onClick={() => clearBlank(id)}
                className={`${chip} mx-1 my-0.5 min-w-[108px] justify-center border-[1.5px] border-line-brand bg-surface align-baseline shadow-sm ${answerResultRing}`}
              >
                {val}
              </button>
            ) : (
              <button
                key={`b-${id}-${i}`}
                type="button"
                disabled={disabled}
                aria-label={`Chỗ trống ${id}`}
                aria-pressed={isActive}
                onClick={() => { sfx('pop'); setSelectedId(id) }}
                className={`mx-1 my-0.5 inline-flex h-10 min-w-[108px] items-center justify-center rounded-[12px] border-2 border-dashed px-3 align-baseline text-sm font-bold transition-colors ${
                  isActive ? 'border-brand bg-brand-soft/40 text-brand-strong ring-2 ring-brand/20' : 'border-line-input bg-muted/80 text-ink-muted hover:border-line-brand'
                }`}
              >
                {isActive ? 'Chọn từ…' : ' '}
              </button>
            )
          })}
        </p>
        <p className="text-sm text-ink-secondary">Chạm từ bên dưới để điền, chạm từ đã điền để gỡ.</p>
      </section>
      <section aria-label="Hộp từ" className={panel}>
        <h3 className={panelTitle}>Hộp từ</h3>
        <div className="flex flex-wrap gap-2.5">
          {words.map((w) => {
            const locked = !allowReuse && used.has(w)
            return (
              <button
                key={w}
                type="button"
                disabled={disabled || locked}
                onClick={(e) => { popBounce(e.currentTarget); pickWord(w) }}
                className={`${chip} ${locked ? 'border-[1.5px] border-dashed border-line bg-muted/60 text-transparent shadow-none !opacity-45 select-none' : 'border-[1.5px] border-line bg-surface shadow-sm hover:border-brand'}`}
              >
                {w}
              </button>
            )
          })}
        </div>
      </section>
    </div>
  )
}
