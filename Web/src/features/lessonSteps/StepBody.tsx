import { useState, type ComponentType, type ReactNode } from 'react'
import { btnNeutral } from '../lectures/ui'
import { AudioButton } from './AudioButton'
import type { Content, Example, Line, StepType } from './types'

// Phần trình bày của từng loại bước; câu hỏi do LessonSteps dựng bên dưới (trừ ô trống trong bảng).
export interface BodyProps {
  content: Content
  blank: (questionId: string) => ReactNode
}

const card = 'min-w-0 break-words rounded-2xl border border-line bg-surface p-3'

// Chạm từ có nghĩa để xem nghĩa.
function Words({ line }: { line: Line }) {
  const [open, setOpen] = useState<string | null>(null)
  const meanings = new Map((line.vocabulary ?? []).map((o) => [o.id.toLowerCase(), o.text]))
  return (
    <>
      <p lang="en" className="text-base font-semibold text-ink">
        {line.text.split(/(\s+)/).map((part, i) => {
          const meaning = meanings.get(part.replace(/^[^\p{L}\p{N}]+|[^\p{L}\p{N}]+$/gu, '').toLowerCase())
          return meaning ? (
            <button key={i} type="button" onClick={() => setOpen(`${part}: ${meaning}`)} className="font-bold text-brand-strong underline decoration-dotted">{part}</button>
          ) : part
        })}
      </p>
      {open && <p role="status" className="text-sm font-semibold text-ink-secondary">{open}</p>}
    </>
  )
}

function Scenario({ content }: BodyProps) {
  return (
    <div className="flex flex-col gap-2">
      {(content.lines ?? []).map((l, i) => (
        <div key={i} className={`${card} flex items-start gap-2`}>
          <div className="min-w-0 flex-1">
            <Words line={l} />
          </div>
          <AudioButton url={l.audioUrl} />
        </div>
      ))}
    </div>
  )
}

function Reading({ content }: BodyProps) {
  const [shown, setShown] = useState<number[]>([])
  return (
    <div className="flex flex-col gap-2">
      {(content.lines ?? []).map((l, i) => {
        const on = shown.includes(i)
        return (
          <div key={i} className={`${card} flex flex-col gap-2`}>
            <p lang="en" className="font-semibold text-ink">{l.text}</p>
            {on && <p className="text-sm font-semibold text-ink-secondary">{l.translation}</p>}
            <div className="flex flex-wrap gap-2">
              <AudioButton url={l.audioUrl} />
              <button type="button" aria-expanded={on} className={btnNeutral} onClick={() => setShown(on ? shown.filter((x) => x !== i) : [...shown, i])}>
                {on ? 'Ẩn tiếng Việt' : 'Xem tiếng Việt'}
              </button>
            </div>
          </div>
        )
      })}
    </div>
  )
}

// Đổi chủ ngữ xem câu đổi theo, lật thẻ xem ví dụ.
function Examples({ examples }: { examples: Example[] }) {
  const [at, setAt] = useState(0)
  const [flipped, setFlipped] = useState(false)
  const e = examples[Math.min(at, examples.length - 1)]
  return (
    <div className="flex flex-col gap-2">
      <div role="group" aria-label="Chủ ngữ" className="flex flex-wrap gap-2">
        {examples.map((x, i) => (
          <button key={i} type="button" aria-pressed={i === at} onClick={() => { setAt(i); setFlipped(false) }} className={`min-h-11 rounded-full border-2 px-4 text-sm font-bold ${i === at ? 'border-brand bg-brand-soft text-brand-strong' : 'border-line text-ink'}`}>
            {x.subject}
          </button>
        ))}
      </div>
      <p lang="en" aria-live="polite" className={`${card} text-lg font-black text-ink`}>{e.sentence}</p>
      {e.example && (
        <button type="button" aria-pressed={flipped} onClick={() => setFlipped(!flipped)} className={`${card} text-left font-semibold text-ink`}>
          {flipped ? e.example : 'Lật thẻ ví dụ'}
        </button>
      )}
    </div>
  )
}

function Rule({ content, blank }: BodyProps) {
  return (
    <div className="flex min-w-0 flex-col gap-3">
      {!!content.examples?.length && <Examples examples={content.examples} />}
      {!!content.table?.length && (
        // Bảng rộng thì cuộn trong khung, không làm tràn màn 360px.
        <div className="max-w-full overflow-x-auto rounded-2xl border border-line">
          <table className="w-full border-collapse text-sm font-semibold text-ink">
            <tbody>
              {content.table.map((row, r) => (
                <tr key={r} className="border-b border-line last:border-0">
                  {row.map((c, i) => (
                    <td key={i} className="border-r border-line p-2 align-top last:border-0">{c.questionId ? blank(c.questionId) : c.text}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}

function Recap({ content }: BodyProps) {
  return (
    <ul className="flex flex-col gap-2">
      {(content.cards ?? []).map((c, i) => (
        <li key={i} className={`${card} whitespace-pre-line bg-brand-soft font-bold text-ink`}>{c}</li>
      ))}
    </ul>
  )
}

const bodies: Partial<Record<StepType, ComponentType<BodyProps>>> = {
  SCENARIO: Scenario,
  RULE: Rule,
  RECAP: Recap,
  BILINGUAL_READING: Reading,
}

export function StepBody({ type, ...props }: BodyProps & { type: StepType }) {
  const Body = bodies[type]
  return Body ? <Body {...props} /> : null
}
