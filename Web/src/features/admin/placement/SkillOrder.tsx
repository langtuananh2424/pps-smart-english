import { useLayoutEffect, useRef, useState } from 'react'
import { labelClass } from '../../../components/staff'
import { SKILL_LABEL } from '../cms/exams/api'

const MOVE = 'inline-flex size-11 items-center justify-center rounded-[8px] border border-line bg-surface text-[16px] font-bold text-ink hover:bg-page focus-visible:outline-2 focus-visible:outline-brand aria-disabled:opacity-40 md:size-8'

// present: kỹ năng đề có câu; chưa biết thì hiện đủ, không làm mờ.
export function SkillOrder({ order, present, onChange, error }: { order: string[]; present?: Set<string>; onChange: (order: string[]) => void; error?: string }) {
  const pressed = useRef<HTMLButtonElement | null>(null)
  const [moved, setMoved] = useState('')
  // Dòng đổi chỗ trong DOM làm nút mất focus: trả lại nút vừa bấm.
  useLayoutEffect(() => pressed.current?.focus(), [order])
  const move = (at: number, to: number, button: HTMLButtonElement) => {
    if (to < 0 || to >= order.length) return
    const next = [...order]
    ;[next[at], next[to]] = [next[to], next[at]]
    pressed.current = button
    setMoved(`${SKILL_LABEL[order[at]] ?? order[at]} ở vị trí ${to + 1}`)
    onChange(next)
  }

  return (
    <fieldset className="flex flex-col gap-1.5" aria-describedby={error ? 'ps-order-err' : undefined}>
      <legend className={`mb-1.5 ${labelClass}`}>Thứ tự kỹ năng</legend>
      <ol className="flex flex-col gap-1">
        {order.map((skill, i) => {
          const name = SKILL_LABEL[skill] ?? skill
          const absent = !!present && !present.has(skill)
          return (
            <li key={skill} className="flex items-center gap-2 rounded-[8px] border border-line px-3 py-1">
              <span className={`min-w-0 flex-1 text-[14px] font-bold ${absent ? 'text-ink-muted' : 'text-ink'}`}>
                {i + 1}. {name}
                {absent && <span className="ml-2 text-xs font-medium">Đề không có</span>}
              </span>
              <button type="button" className={MOVE} aria-label={`Đưa ${name} lên`} aria-disabled={i === 0} onClick={(e) => move(i, i - 1, e.currentTarget)}>
                ↑
              </button>
              <button type="button" className={MOVE} aria-label={`Đưa ${name} xuống`} aria-disabled={i === order.length - 1} onClick={(e) => move(i, i + 1, e.currentTarget)}>
                ↓
              </button>
            </li>
          )
        })}
      </ol>
      <p role="status" className="sr-only">{moved}</p>
      {error && <p id="ps-order-err" role="alert" className="text-xs font-bold text-danger-fg">{error}</p>}
    </fieldset>
  )
}
