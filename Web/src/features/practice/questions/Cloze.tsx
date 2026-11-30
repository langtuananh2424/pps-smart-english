import type { Answer, QuestionProps } from '../types'
import { answerResult, field, fieldLabel } from './ui'

type Blanks = Record<string, string>
const blanksOf = (v: Answer | undefined) => (v?.blanks ?? {}) as Blanks

export const clozeAnswered = (v: Answer | undefined) => Object.values(blanksOf(v)).some((s) => s.trim())

// Điền trực tiếp vào từng chỗ trống {id} trong đoạn văn; dùng labels[id] làm placeholder và aria-label.
export function Cloze({ question, value, onChange, disabled }: QuestionProps) {
  const blanks = blanksOf(value)
  const ids = question.payload.blanks as string[]
  const labels = (question.payload.labels ?? {}) as Record<string, string> // D-70, tùy chọn
  const raw = String(question.payload.text ?? '')
  const parts = raw.split(/(\{[^}]+\})/g)
  const set = (id: string, v: string) => {
    const next = { ...blanks, [id]: v }
    onChange(Object.values(next).some((s) => s.trim()) ? { blanks: next } : undefined)
  }

  const inlineInput = (id: string, key: string) => {
    const val = blanks[id] ?? ''
    const label = labels[id] ?? `Chỗ trống ${id}`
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
        onChange={(e) => set(id, e.target.value)}
        className={`mx-1 my-0.5 inline-block h-10 rounded-[10px] border-[1.5px] border-line-input bg-input px-3 align-baseline text-center text-base font-bold text-ink outline-none placeholder:font-semibold placeholder:text-ink-muted focus:border-brand disabled:opacity-60 ${val.trim() ? answerResult : ''}`}
      />
    )
  }

  const missing = ids.filter((id) => !raw.includes(`{${id}}`))

  return (
    <div className="flex flex-col gap-4">
      <p className="text-lg font-semibold leading-[2.6] text-ink whitespace-pre-wrap">
        {parts.map((part, i) => {
          const m = /^\{([^}]+)\}$/.exec(part)
          if (!m) return <span key={`t-${i}`}>{part}</span>
          return inlineInput(m[1], `b-${m[1]}-${i}`)
        })}
      </p>
      {missing.map((id) => (
        <label key={id} className={`${fieldLabel} flex flex-col gap-1.5`}>
          {labels[id] ?? `Chỗ trống ${id}`}
          <input value={blanks[id] ?? ''} disabled={disabled} maxLength={100} placeholder="Nhập câu trả lời…" onChange={(e) => set(id, e.target.value)} className={`${field} ${blanks[id]?.trim() ? answerResult : ''}`} />
        </label>
      ))}
    </div>
  )
}
