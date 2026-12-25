import type { ReactNode } from 'react'
import { stepLabel, type QuestionState, type Step, type StepState } from './types'

function outcome(s: QuestionState | undefined) {
  if (!s || s.skipped) return { text: 'Bỏ qua', tone: 'text-ink-secondary' }
  if (s.correct == null) return { text: 'Đã lưu', tone: 'text-success-fg' }
  if (!s.correct) return { text: 'Chưa đúng', tone: 'text-danger-fg' }
  return { text: s.tries > 1 ? `Đúng sau ${s.tries} lần` : 'Đúng', tone: 'text-success-fg' }
}

export function Results({ steps, states, children }: { steps: Step[]; states: Record<number, StepState>; children?: ReactNode }) {
  return (
    <section aria-labelledby="steps-result" className="flex flex-col gap-3">
      <h2 id="steps-result" className="text-xl font-black text-ink">Kết quả</h2>
      <ol className="flex flex-col gap-2">
        {steps.map((s, i) => (
          <li key={s.id} className="rounded-2xl border border-line bg-surface p-3">
            <p className="font-extrabold text-ink">{i + 1}. {s.content.title || stepLabel[s.type]}</p>
            <ul className="mt-1 flex flex-col gap-1">
              {(s.content.questions ?? []).map((q) => {
                const o = outcome(states[s.id]?.questions[q.id])
                return (
                  <li key={q.id} className="flex items-start justify-between gap-2 text-sm font-semibold">
                    <span className="min-w-0 break-words text-ink">{q.prompt}</span>
                    <span className={`shrink-0 font-black ${o.tone}`}>{o.text}</span>
                  </li>
                )
              })}
            </ul>
          </li>
        ))}
      </ol>
      {children}
    </section>
  )
}
