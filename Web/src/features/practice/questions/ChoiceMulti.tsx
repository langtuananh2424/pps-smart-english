import { popBounce } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, QuestionProps } from '../types'
import { choiceHtml, option, optionCode } from './ui'

const idsOf = (v: Answer | undefined) => (v?.choiceIds ?? []) as number[]

export const choiceMultiAnswered = (v: Answer | undefined) => idsOf(v).length > 0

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
      <div role="group" aria-label="Các lựa chọn" className="flex flex-col gap-3">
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
            </div>
          )
        }
