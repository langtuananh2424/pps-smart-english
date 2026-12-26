import { popBounce } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, QuestionProps } from '../types'
import { PickSelect, pickOptions } from '../layout/controls'
import { MatchLines } from './MatchLines'
import { answerResult, fieldLabel, optionCode } from './ui'

type Item = { id: string; text: string }
const matchesOf = (v: Answer | undefined) => (v?.matches ?? {}) as Record<string, string>
const code = (i: number) => String.fromCharCode(65 + i)

export const matchAnswered = (v: Answer | undefined) => Object.values(matchesOf(v)).some(Boolean) || (typeof v?.value === 'string' && v.value !== '')

// D-202: payload.item = một mục chọn từ danh sách chung của nhóm (Cách B); payload.items = cả bảng nối cặp (Cách A).
// Cách A có payload.display: LINES = nối bằng đường vẽ, BUTTONS (mặc định) = nút chọn A, B.
export function Match(props: QuestionProps) {
  const p = props.question.payload
  if (p?.item !== undefined) return <MatchSingle {...props} />
  return p?.display === 'LINES' ? <MatchLines {...props} /> : <MatchTable {...props} />
}

export { linesComplete } from './MatchLines'

function MatchSingle({ value, onChange, disabled, layout }: QuestionProps) {
  const sfx = useSfx()
  const options = pickOptions(layout)
  if (options.length === 0) return <p className="text-sm font-semibold text-ink-secondary">Thiếu danh sách lựa chọn của nhóm.</p>
  const codes = layout?.kind === 'OPTIONS' && options.length >= 5
  const picked = codes ? options.find((o) => o.id === value?.value) : undefined
  return (
    <div className="flex flex-col gap-2">
      <PickSelect label="Chọn đáp án" codes={codes} value={value?.value as string | undefined} options={options} disabled={disabled} onChange={(v) => { sfx('pop'); onChange(v ? { value: v } : undefined) }} />
      {picked && <p className="text-sm font-semibold text-ink-secondary">{picked.text}</p>}
    </div>
  )
}

// Ngân hàng đáp án A, B… ở trên; nhiều lựa chọn (>= 5) thì hiện nút chữ cái gọn để không tràn màn hình.
function MatchTable({ question, value, onChange, disabled }: QuestionProps) {
  const sfx = useSfx()
  const { items, options, reuse: allowReuse } = question.payload as { items: Item[]; options: Item[]; reuse?: boolean }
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
