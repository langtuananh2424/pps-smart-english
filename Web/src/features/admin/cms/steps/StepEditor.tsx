import { useState, type ComponentType } from 'react'
import type { Content, Line, StepType } from '../../../lessonSteps/types'
import { KINDS, newId, newQuestion } from './draft'
import { AudioField, ListText, small, Text, toOptions } from './fields'
import { QuestionEditor, type AudioProps } from './QuestionEditor'

interface Props extends AudioProps {
  content: Content
  onChange: (content: Content) => void
}

function LinesEditor({ content, onChange, urls, onUrl, translate, vocabulary }: Props & { translate?: boolean; vocabulary?: boolean }) {
  const lines = content.lines ?? []
  const set = (i: number, patch: Partial<Line>) => onChange({ ...content, lines: lines.map((l, j) => (j === i ? { ...l, ...patch } : l)) })
  return (
    <div className="flex flex-col gap-2">
      {lines.map((l, i) => (
        <fieldset key={i} className="flex min-w-0 flex-col gap-2 rounded-[8px] border border-line p-3">
          <legend className="px-1 text-[13px] font-extrabold text-ink">{translate ? 'Đoạn' : 'Lời thoại'} {i + 1}</legend>
          <Text label="Tiếng Anh" rows={2} max={2000} value={l.text} onChange={(text) => set(i, { text })} />
          <Text label={translate ? 'Tiếng Việt' : 'Tiếng Việt (nếu có)'} rows={2} max={2000} value={l.translation} onChange={(translation) => set(i, { translation })} />
          {vocabulary && (
            <ListText label="Từ xem nghĩa (mỗi dòng: từ = nghĩa)" max={2000} items={(l.vocabulary ?? []).map((v) => `${v.id} = ${v.text}`)}
              onChange={(rows) => set(i, { vocabulary: rows.map((r) => ({ id: r.split('=')[0].trim(), text: r.split('=').slice(1).join('=').trim() })) })} />
          )}
          <AudioField audioId={l.audioId} url={l.audioId ? urls[l.audioId] : undefined} onChange={(audioId, url) => {
            if (audioId && url) onUrl(audioId, url)
            set(i, { audioId })
          }} />
          {lines.length > 1 && <button type="button" className={`${small} self-end`} onClick={() => onChange({ ...content, lines: lines.filter((_, j) => j !== i) })}>Xóa dòng</button>}
        </fieldset>
      ))}
      <button type="button" className={`${small} self-start`} onClick={() => onChange({ ...content, lines: [...lines, { text: '' }] })}>Thêm dòng</button>
    </div>
  )
}

const Scenario = (p: Props) => <LinesEditor {...p} vocabulary />
const Reading = (p: Props) => <LinesEditor {...p} translate />

function PatternHunt({ content, onChange }: Props) {
  const [raw, setRaw] = useState(() => (content.tokens ?? []).map((t) => t.text).join(' '))
  return (
    <Text label="Đoạn văn (mỗi từ chạm được)" rows={3} max={4000} value={raw} onChange={(v) => {
      setRaw(v)
      onChange({ ...content, tokens: toOptions(v.split(/\s+/).filter(Boolean), content.tokens) })
    }} />
  )
}

function GroupSort({ content, onChange }: Props) {
  return (
    <div className="grid gap-2 sm:grid-cols-2">
      {(content.groups ?? []).map((g, i) => (
        <Text key={g.id} label={`Tên nhóm ${i + 1}`} max={400} value={g.text} onChange={(text) => onChange({ ...content, groups: content.groups!.map((x) => (x.id === g.id ? { ...x, text } : x)) })} />
      ))}
    </div>
  )
}

const BLANK = '___'

// Bảng: mỗi dòng một hàng, ô cách nhau bằng "|", ô "___" để học viên điền và sinh một câu.
function RuleEditor({ content, onChange }: Props) {
  const [table, setTable] = useState(() => (content.table ?? []).map((r) => r.map((c) => (c.questionId ? BLANK : (c.text ?? ''))).join(' | ')).join('\n'))
  const setRows = (raw: string) => {
    setTable(raw)
    const old = [...(content.questions ?? [])]
    const questions: NonNullable<Content['questions']> = []
    const rows = raw.split('\n').filter((r) => r.trim()).map((r, i) =>
      r.split('|').map((cell, j) => {
        if (cell.trim() !== BLANK) return { text: cell.trim() }
        const q = old.shift() ?? { ...newQuestion('FILL_BLANK'), id: newId() }
        questions.push({ ...q, prompt: q.prompt || `Ô trống hàng ${i + 1}, cột ${j + 1}` })
        return { questionId: q.id }
      }))
    onChange({ ...content, table: rows, questions })
  }
  return (
    <div className="flex flex-col gap-2">
      <ListText label="Ví dụ (mỗi dòng: chủ ngữ | câu | thẻ ví dụ)" max={8000} items={(content.examples ?? []).map((e) => [e.subject, e.sentence, e.example].filter(Boolean).join(' | '))}
        onChange={(rows) => onChange({ ...content, examples: rows.map((r) => {
          const [subject = '', sentence = '', example = ''] = r.split('|').map((x) => x.trim())
          return { subject, sentence, example }
        }) })} />
      <Text label={`Bảng (ô cách nhau bằng |, ô điền ghi ${BLANK})`} rows={4} max={8000} value={table} onChange={setRows} />
    </div>
  )
}

function Recap({ content, onChange }: Props) {
  return <ListText label="Thẻ tóm tắt (mỗi dòng một thẻ)" max={8000} items={content.cards ?? []} onChange={(cards) => onChange({ ...content, cards })} />
}

const editors: Partial<Record<StepType, ComponentType<Props>>> = {
  SCENARIO: Scenario,
  PATTERN_HUNT: PatternHunt,
  GROUP_SORT: GroupSort,
  RULE: RuleEditor,
  RECAP: Recap,
  BILINGUAL_READING: Reading,
}

export function StepEditor({ type, ...props }: Props & { type: StepType }) {
  const { content, onChange, urls, onUrl } = props
  const Editor = editors[type]
  const kinds = KINDS[type]
  const questions = content.questions ?? []
  // Câu của bảng sinh theo ô trống; tình huống chỉ có một câu.
  const fixed = type === 'RULE' || type === 'SCENARIO'
  return (
    <div className="flex min-w-0 flex-col gap-2">
      <Text label="Tiêu đề bước" max={160} value={content.title} onChange={(title) => onChange({ ...content, title })} />
      {Editor && <Editor {...props} />}
      {questions.map((q, i) => (
        <QuestionEditor key={q.id} content={content} question={q} index={i} kinds={kinds} urls={urls} onUrl={onUrl}
          onChange={(next) => onChange({ ...content, questions: questions.map((x) => (x.id === q.id ? next : x)) })}
          onRemove={!fixed && questions.length > 1 ? () => onChange({ ...content, questions: questions.filter((x) => x.id !== q.id) }) : undefined} />
      ))}
      {!fixed && kinds.length > 0 && (
        <button type="button" className={`${small} self-start`} onClick={() => onChange({ ...content, questions: [...questions, newQuestion(kinds[0])] })}>Thêm câu</button>
      )}
    </div>
  )
}
