import { popBounce } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, QuestionProps } from '../types'
import { answerResult, fieldLabel, optionCode } from './ui'

type Item = { id: string; text: string }
const matchesOf = (v: Answer | undefined) => (v?.matches ?? {}) as Record<string, string>
const code = (i: number) => String.fromCharCode(65 + i)

export const matchOptionsAnswered = (v: Answer | undefined) => Object.values(matchesOf(v)).some(Boolean)

// Ngân hàng đáp án A, B… ở trên; nhiều lựa chọn (>= 5) thì hiện nút chữ cái gọn để không tràn màn hình.
export function MatchOptions({ question, value, onChange, disabled }: QuestionProps) {
  const sfx = useSfx()
  const { items, options, allowReuse } = question.payload as { items: Item[]; options: Item[]; allowReuse?: boolean }
  const matches = matchesOf(value)
  const compact = options.length >= 5
  const ownerByOption = new Map<string, string>()
  if (!allowReuse) {
    for (const [itemId, optId] of Object.entries(matches)) {
      if (optId) ownerByOption.set(optId, itemId)
    }
  }
  const set = (id: string, v: string) => {
    sfx('pop')
    const next = { ...matches }
    if (next[id] === v || !v) {
      delete next[id]
    } else {
      if (!allowReuse) {
        const prevOwner = ownerByOption.get(v)
        if (prevOwner && prevOwner !== id) delete next[prevOwner]
      }
      next[id] = v
    }
    onChange(Object.keys(next).length ? { matches: next } : undefined)
  }
  return (
    <div className="flex flex-col gap-4">
      <ul aria-label="Ngân hàng đáp án" className={`grid gap-2 rounded-md bg-subtle p-3 ${compact ? 'grid-cols-1 sm:grid-cols-2' : 'grid-cols-1'}`}>
        {options.map((o, i) => (
          <li key={o.id} className="flex items-center gap-2.5 text-base font-semibold text-ink">
            <span className={optionCode}>{code(i)}</span>
            {o.text}
          </li>
        ))}
      </ul>
      {items.map((it, i) => (
        <div key={it.id} className="flex flex-col gap-2">
          <span className={fieldLabel}>{i + 1}. {it.text}</span>
          <div role="radiogroup" aria-label={`${i + 1}. ${it.text}`} className="flex flex-wrap gap-2">
            {options.map((o, j) => {
              const active = matches[it.id] === o.id
              const owner = ownerByOption.get(o.id)
              const usedByOther = !allowReuse && owner !== undefined && owner !== it.id
              return (
                <button
                  key={o.id}
                  type="button"
                  role="radio"
                  aria-checked={active}
                  aria-label={`${code(j)}. ${o.text}`}
                  title={o.text}
                  disabled={disabled}
                  onClick={(e) => { popBounce(e.currentTarget); set(it.id, o.id) }}
                  className={`inline-flex min-h-10 items-center justify-center gap-2 rounded-[12px] border-[1.5px] text-[15px] font-bold motion-safe:transition-[transform,colors] motion-safe:active:scale-95 disabled:opacity-60 ${
                    compact ? 'min-w-11 px-3 py-1.5' : 'px-3.5 py-1.5'
                  } ${
                    active
                      ? `border-brand bg-subtle text-ink shadow-sm ${answerResult}`
                      : usedByOther
                        ? 'border-line bg-muted text-ink-muted hover:border-line-brand hover:text-ink'
                        : 'border-line bg-surface text-ink hover:border-line-brand'
                  }`}
                >
                  <span className={compact ? 'text-sm font-extrabold' : optionCode}>{code(j)}</span>
                  {!compact && <span>{o.text}</span>}
                </button>
              )
            })}
          </div>
        </div>
      ))}
    </div>
  )
}
