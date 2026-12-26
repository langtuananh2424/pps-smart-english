import type { ComponentType } from 'react'
import type { Answer, Content, Option, Question, QuestionKind } from './types'

export interface InputProps {
  content: Content
  question: Question
  value: Answer | undefined
  onChange: (value: Answer) => void
  disabled: boolean
}

const pill = (on: boolean) =>
  `min-h-11 max-w-full break-words rounded-xl border-2 px-3 py-2 text-left text-sm font-bold disabled:opacity-70 ${on ? 'border-brand bg-brand-soft text-brand-strong' : 'border-line bg-surface text-ink'}`
const field = 'min-h-11 w-full min-w-0 rounded-xl border-2 border-line bg-surface px-3 text-base font-semibold text-ink'

function Choices({ options, selected, onPick, disabled, label }: { options: Option[]; selected: string[]; onPick: (id: string) => void; disabled: boolean; label: string }) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-2">
      {options.map((o) => (
        <button key={o.id} type="button" disabled={disabled} aria-pressed={selected.includes(o.id)} onClick={() => onPick(o.id)} className={pill(selected.includes(o.id))}>
          {o.text}
        </button>
      ))}
    </div>
  )
}

const one = (v: Answer | undefined) => (typeof v === 'string' ? [v] : [])
const many = (v: Answer | undefined) => (Array.isArray(v) ? v : [])

function ChoiceOne({ question, value, onChange, disabled }: InputProps) {
  return <Choices label={question.prompt} options={question.options ?? []} selected={one(value)} onPick={onChange} disabled={disabled} />
}

function GroupPick({ content, question, value, onChange, disabled }: InputProps) {
  return <Choices label={question.prompt} options={content.groups ?? []} selected={one(value)} onPick={onChange} disabled={disabled} />
}

function Tokens({ content, question, value, onChange, disabled }: InputProps) {
  const picked = many(value)
  return (
    <Choices label={question.prompt} options={content.tokens ?? []} selected={picked} disabled={disabled}
      onPick={(id) => onChange(picked.includes(id) ? picked.filter((x) => x !== id) : [...picked, id])} />
  )
}

// Xếp câu bằng bấm chọn, không cần kéo thả.
function Ordering({ question, value, onChange, disabled }: InputProps) {
  const options = question.options ?? []
  const picked = many(value)
  return (
    <div className="flex flex-col gap-2">
      <div role="group" aria-label="Câu đã xếp" aria-live="polite" className="flex min-h-14 flex-wrap gap-2 rounded-xl border-2 border-dashed border-line p-1.5">
        {picked.map((id) => (
          <button key={id} type="button" disabled={disabled} className={pill(true)} onClick={() => onChange(picked.filter((x) => x !== id))}>
            {options.find((o) => o.id === id)?.text}
          </button>
        ))}
      </div>
      <Choices label="Khối còn lại" options={options.filter((o) => !picked.includes(o.id))} selected={[]} onPick={(id) => onChange([...picked, id])} disabled={disabled} />
    </div>
  )
}

function FixError({ question, value, onChange, disabled }: InputProps) {
  const v = typeof value === 'object' && !Array.isArray(value) ? value : { token: '', replacement: '' }
  return (
    <div className="flex flex-col gap-2">
      <Choices label="Chọn từ sai" options={question.options ?? []} selected={v.token ? [v.token] : []} onPick={(token) => onChange({ token, replacement: v.replacement ?? '' })} disabled={disabled} />
      <input aria-label="Sửa thành" placeholder="Sửa thành" maxLength={250} disabled={disabled} value={v.replacement ?? ''} onChange={(e) => onChange({ token: v.token, replacement: e.target.value })} className={field} />
    </div>
  )
}

function FillBlank({ question, value, onChange, disabled }: InputProps) {
  return <input aria-label={question.prompt} maxLength={250} disabled={disabled} value={typeof value === 'string' ? value : ''} onChange={(e) => onChange(e.target.value)} className={field} />
}

function Personal({ question, value, onChange, disabled }: InputProps) {
  return <textarea aria-label={question.prompt} rows={2} maxLength={1000} disabled={disabled} value={typeof value === 'string' ? value : ''} onChange={(e) => onChange(e.target.value)} className={`${field} py-2`} />
}

const inputs: Record<QuestionKind, ComponentType<InputProps>> = {
  CHOICE_ONE: ChoiceOne,
  FILL_BLANK: FillBlank,
  ORDERING: Ordering,
  SELECT_TOKENS: Tokens,
  GROUP_SORT: GroupPick,
  ERROR_CORRECTION: FixError,
  PERSONAL: Personal,
}

export function AnswerInput(props: InputProps) {
  const Input = inputs[props.question.kind]
  return <Input {...props} />
}

export function answered(kind: QuestionKind, v: Answer | undefined) {
  if (kind === 'ERROR_CORRECTION') return typeof v === 'object' && !Array.isArray(v) && !!v.token && !!v.replacement?.trim()
  return Array.isArray(v) ? v.length > 0 : typeof v === 'string' && v.trim() !== ''
}
