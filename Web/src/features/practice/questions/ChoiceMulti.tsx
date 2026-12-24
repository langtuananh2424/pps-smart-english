import { popBounce } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, QuestionProps } from '../types'
import { ChoiceList } from './ChoiceList'
import { choiceHtml, option, optionCode } from './ui'

const idsOf = (v: Answer | undefined): number[] => Array.isArray(v?.choiceIds) ? v.choiceIds : []

export const choiceMultiAnswered = (v: Answer | undefined) => idsOf(v).length > 0

export function ChoicePickHint({ pick }: { pick: unknown }) {
  return typeof pick === 'number' && Number.isInteger(pick) && pick >= 2
    ? <p className="text-sm font-semibold text-ink-secondary">Chọn {pick} đáp án</p>
    : null
}

// Bật/tắt từng lựa chọn; bỏ hết thì không còn bài làm.
export function ChoiceMulti({ question, value, onChange, disabled }: QuestionProps) {
  const sfx = useSfx()
  const ids = idsOf(value)
  const toggle = (id: number, target: HTMLElement) => {
    sfx('pop')
    popBounce(target)
    const next = ids.includes(id) ? ids.filter((x) => x !== id) : [...ids, id]
    onChange(next.length ? { choiceIds: next } : undefined)
  }
  return (
    <ChoiceList role="group" choices={question.choices ?? []} hint={<ChoicePickHint pick={question.payload?.pick} />}>
      {(question.choices ?? []).map((c) => {
        const active = ids.includes(c.id)
        return (
          <button key={c.id} type="button" role="checkbox" aria-checked={active} disabled={disabled} onClick={(e) => toggle(c.id, e.currentTarget)} className={option(active)}>
            <span className={optionCode}>{c.label}</span>
            {/* contentHtml do máy chủ đã làm sạch */}
            {c.contentHtml ? <span className={choiceHtml} dangerouslySetInnerHTML={{ __html: c.contentHtml }} /> : <span>{c.content}</span>}
          </button>
        )
      })}
    </ChoiceList>
  )
}
