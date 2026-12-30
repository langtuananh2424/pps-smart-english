import { useLayoutEffect, useRef, useState } from 'react'
import { labelClass } from '../../../components/staff'
import { SKILL_LABEL } from '../cms/exams/api'

const MOVE = 'inline-flex size-11 items-center justify-center rounded-[8px] border border-line bg-surface text-[16px] font-bold text-ink hover:bg-page focus-visible:outline-2 focus-visible:outline-brand aria-disabled:opacity-40 md:size-8'

// present: kỹ năng đề có câu; chưa biết thì hiện đủ, chưa cho bật tắt. selected null = bật hết.
export function SkillOrder({ order, present, selected, onChange, onSelect, error }: { order: string[]; present?: Set<string>; selected: string[] | null; onChange: (order: string[]) => void; onSelect: (skill: string, on: boolean) => void; error?: string }) {
  const pressed = useRef<HTMLButtonElement | null>(null)
  const [moved, setMoved] = useState('')
  // Dòng đổi chỗ trong DOM làm nút mất focus: trả lại nút vừa bấm.
  useLayoutEffect(() => pressed.current?.focus(), [order])
  // Đổi chỗ giữa các dòng đang hiện; kỹ năng ẩn giữ nguyên chỗ.
  const shown = present ? order.filter((s) => present.has(s)) : order
  const isOff = (skill: string) => !!present && !!selected && !selected.includes(skill)
  const active = shown.filter((s) => !isOff(s))
  const move = (at: number, to: number, button: HTMLButtonElement) => {
    if (to < 0 || to >= shown.length) return
    const [from, other] = [order.indexOf(shown[at]), order.indexOf(shown[to])]
    const next = [...order]
    ;[next[from], next[other]] = [next[other], next[from]]
    pressed.current = button
    setMoved(`${SKILL_LABEL[shown[at]] ?? shown[at]} ở vị trí ${to + 1}`)
    onChange(next)
  }

  return (
    <fieldset className="flex flex-col gap-1.5" aria-describedby={error ? 'ps-order-err' : undefined}>
      <legend className={`mb-1.5 ${labelClass}`}>Kỹ năng và thứ tự</legend>
      <ol className="flex flex-col gap-1">
        {shown.map((skill, i) => {
          const name = SKILL_LABEL[skill] ?? skill
          const off = isOff(skill)
          return (
            <li key={skill} className="flex items-center gap-2 rounded-[8px] border border-line px-3 py-1">
              {present && (
                <label className="-ml-3 inline-flex size-11 shrink-0 cursor-pointer items-center justify-center md:size-8">
                  <input type="checkbox" aria-label={name} checked={!off} onChange={(e) => onSelect(skill, e.target.checked)} className="size-5 accent-brand" />
                </label>
              )}
              <span className={`min-w-0 flex-1 text-[14px] font-bold ${off ? 'text-ink-muted' : 'text-ink'}`}>
                {off ? name : `${active.indexOf(skill) + 1}. ${name}`}
              </span>
              <button type="button" className={MOVE} aria-label={`Đưa ${name} lên`} aria-disabled={i === 0} onClick={(e) => move(i, i - 1, e.currentTarget)}>
                ↑
              </button>
              <button type="button" className={MOVE} aria-label={`Đưa ${name} xuống`} aria-disabled={i === shown.length - 1} onClick={(e) => move(i, i + 1, e.currentTarget)}>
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
