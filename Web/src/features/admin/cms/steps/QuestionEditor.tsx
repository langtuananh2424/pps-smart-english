import { useId } from 'react'
import type { Content, Question, QuestionKind } from '../../../lessonSteps/types'
import { newId, newQuestion } from './draft'
import { AudioField, input, ListText, small, Text, toOptions } from './fields'

export interface AudioProps {
  urls: Record<string, string>
  onUrl: (id: number, url: string) => void
}

const kindLabel: Record<QuestionKind, string> = {
  CHOICE_ONE: 'Chọn một',
  FILL_BLANK: 'Điền từ',
  ORDERING: 'Sắp xếp',
  SELECT_TOKENS: 'Chạm từ',
  GROUP_SORT: 'Xếp nhóm',
  ERROR_CORRECTION: 'Sửa lỗi',
  PERSONAL: 'Tự viết',
}

interface KeyProps { content: Content; question: Question; set: (patch: Partial<Question>) => void }

function ChoiceKey({ question, set }: KeyProps) {
  const name = useId()
  const options = question.options ?? []
  return (
    <fieldset className="flex flex-col gap-1">
      <legend className="text-xs font-bold text-ink-secondary">Lựa chọn, đánh dấu đáp án đúng</legend>
      {options.map((o, i) => (
        <div key={o.id} className="flex items-center gap-2">
          <input type="radio" name={name} aria-label={`Đúng: lựa chọn ${i + 1}`} checked={question.answer === o.id} onChange={() => set({ answer: o.id })} className="size-5 shrink-0" />
          <input aria-label={`Lựa chọn ${i + 1}`} maxLength={400} className={input} value={o.text} onChange={(e) => set({ options: options.map((x) => (x.id === o.id ? { ...x, text: e.target.value } : x)) })} />
          <button type="button" aria-label={`Xóa lựa chọn ${i + 1}`} className={small} onClick={() => set({ options: options.filter((x) => x.id !== o.id), answer: question.answer === o.id ? null : question.answer })}>×</button>
        </div>
      ))}
      <button type="button" className={`${small} self-start`} onClick={() => set({ options: [...options, { id: newId(), text: '' }] })}>Thêm lựa chọn</button>
    </fieldset>
  )
}

function FillKey({ question, set }: KeyProps) {
  return <ListText label="Đáp án chấp nhận (mỗi dòng một đáp án)" max={2000} items={(question.answer as string[] | null) ?? []} onChange={(a) => set({ answer: a })} />
}

function OrderKey({ question, set }: KeyProps) {
  return (
    <ListText label="Các khối theo đúng thứ tự (mỗi dòng một khối)" max={2000} items={(question.options ?? []).map((o) => o.text)} onChange={(t) => {
      const options = toOptions(t, question.options)
      set({ options, answer: options.map((o) => o.id) })
    }} />
  )
}

function ErrorKey({ question, set }: KeyProps) {
  const key = (question.answer ?? { token: '', replacements: [] }) as { token: string; replacements: string[] }
  const options = question.options ?? []
  return (
    <div className="flex flex-col gap-2">
      <Text label="Câu có lỗi" max={1000} value={options.map((o) => o.text).join(' ')} onChange={(v) => {
        // giữ dấu cách cuối khi đang gõ
        const next = toOptions(v.split(' '), options)
        set({ options: next, answer: { token: next.some((o) => o.id === key.token) ? key.token : '', replacements: key.replacements } })
      }} />
      <div role="group" aria-label="Từ sai" className="flex flex-wrap gap-1">
        {options.filter((o) => o.text).map((o) => (
          <button key={o.id} type="button" aria-pressed={key.token === o.id} className={`${small} ${key.token === o.id ? '!border-brand !bg-brand-soft' : ''}`} onClick={() => set({ answer: { token: o.id, replacements: key.replacements } })}>{o.text}</button>
        ))}
      </div>
      <ListText label="Cách sửa đúng (mỗi dòng một cách)" max={2000} items={key.replacements} onChange={(replacements) => set({ answer: { token: key.token, replacements } })} />
    </div>
  )
}

function GroupKey({ content, question, set }: KeyProps) {
  return (
    <label className="flex flex-col gap-1 text-xs font-bold text-ink-secondary">
      Thuộc nhóm
      <select className={input} value={(question.answer as string) ?? ''} onChange={(e) => set({ answer: e.target.value || null })}>
        <option value="">Chọn nhóm</option>
        {(content.groups ?? []).map((g, i) => <option key={g.id} value={g.id}>{g.text || `Nhóm ${i + 1}`}</option>)}
      </select>
    </label>
  )
}

function TokenKey({ content, question, set }: KeyProps) {
  const picked = (question.answer as string[] | null) ?? []
  return (
    <div role="group" aria-label="Từ cần tìm" className="flex flex-wrap gap-1">
      {(content.tokens ?? []).map((t) => (
        <button key={t.id} type="button" aria-pressed={picked.includes(t.id)} className={`${small} ${picked.includes(t.id) ? '!border-brand !bg-brand-soft' : ''}`}
          onClick={() => set({ answer: picked.includes(t.id) ? picked.filter((x) => x !== t.id) : [...picked, t.id] })}>{t.text}</button>
      ))}
    </div>
  )
}

const keys = { CHOICE_ONE: ChoiceKey, FILL_BLANK: FillKey, ORDERING: OrderKey, ERROR_CORRECTION: ErrorKey, GROUP_SORT: GroupKey, SELECT_TOKENS: TokenKey }

interface Props extends AudioProps {
  content: Content
  question: Question
  index: number
  kinds: QuestionKind[]
  onChange: (q: Question) => void
  onRemove?: () => void
}

export function QuestionEditor({ content, question, index, kinds, urls, onUrl, onChange, onRemove }: Props) {
  const set = (patch: Partial<Question>) => onChange({ ...question, ...patch })
  const Key = question.kind === 'PERSONAL' ? null : keys[question.kind]
  return (
    <fieldset className="flex min-w-0 flex-col gap-2 rounded-[8px] border border-line bg-page p-3">
      <legend className="px-1 text-[13px] font-extrabold text-ink">Câu {index + 1}</legend>
      {kinds.length > 1 && (
        <label className="flex flex-col gap-1 text-xs font-bold text-ink-secondary">
          Kiểu câu
          <select className={input} value={question.kind} onChange={(e) => onChange({ ...newQuestion(e.target.value as QuestionKind), id: question.id, prompt: question.prompt })}>
            {kinds.map((k) => <option key={k} value={k}>{kindLabel[k]}</option>)}
          </select>
        </label>
      )}
      <Text label={question.kind === 'GROUP_SORT' ? 'Từ cần xếp' : 'Câu hỏi'} max={1000} value={question.prompt} onChange={(prompt) => set({ prompt })} />
      {Key && <Key content={content} question={question} set={set} />}
      {question.kind !== 'PERSONAL' && (
        <div className="grid gap-2 sm:grid-cols-2">
          <Text label="Gợi ý (sai lần 1)" max={800} value={question.hint} onChange={(hint) => set({ hint })} />
          <Text label="Giải thích" max={1600} value={question.explanation} onChange={(explanation) => set({ explanation })} />
        </div>
      )}
      <AudioField audioId={question.audioId} url={question.audioId ? urls[question.audioId] : undefined} onChange={(audioId, url) => {
        if (audioId && url) onUrl(audioId, url)
        set({ audioId })
      }} />
      {onRemove && <button type="button" className={`${small} self-end`} onClick={onRemove}>Xóa câu</button>}
    </fieldset>
  )
}
