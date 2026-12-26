import { SKILL_LABEL } from './labels'
import type { LiveStep } from './types'

const STATUS = { DONE: 'đã xong', CURRENT: 'đang làm', TODO: 'chưa làm' }
const TONE = {
  DONE: 'bg-subtle text-brand-ink',
  CURRENT: 'border-2 border-brand-strong bg-surface text-ink underline underline-offset-4',
  TODO: 'border border-dashed border-line bg-surface text-ink-secondary',
}

// Tiến trình các phần theo thứ tự của lượt. Trạng thái nhận ra được không cần màu: dấu ✓, số thứ tự, viền, gạch chân.
export function StepBar({ steps }: { steps: LiveStep[] }) {
  return (
    <ol aria-label="Tiến trình bài thi" className="mx-auto flex w-full max-w-2xl shrink-0 flex-wrap justify-center gap-1.5 px-2 py-1">
      {steps.map((s, i) => (
        <li key={s.skill} aria-current={s.status === 'CURRENT' ? 'step' : undefined} className={`whitespace-nowrap rounded-full px-3 py-1 text-xs font-extrabold ${TONE[s.status]}`}>
          <span aria-hidden="true">{s.status === 'DONE' ? '✓' : `${i + 1}.`} </span>
          {SKILL_LABEL[s.skill] ?? s.skill}
          <span className="sr-only">, {STATUS[s.status]}</span>
        </li>
      ))}
    </ol>
  )
}
