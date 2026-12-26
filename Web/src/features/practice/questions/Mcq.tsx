import { popBounce } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, QuestionProps } from '../types'
import { ChoiceList } from './ChoiceList'
import { choiceHtml, option, optionCode } from './ui'

export const mcqAnswered = (v: Answer | undefined) => v?.choiceId != null

export function Mcq({ question, value, onChange, disabled }: QuestionProps) {
  const sfx = useSfx()
  return (
    <ChoiceList role="radiogroup" choices={question.choices ?? []}>
      {(question.choices ?? []).map((c) => {
        const active = value?.choiceId === c.id
        return (
          <button
            key={c.id}
            type="button"
            role="radio"
            aria-checked={active}
            disabled={disabled}
            onClick={(e) => {
              sfx('pop')
              popBounce(e.currentTarget)
              onChange({ choiceId: c.id })
            }}
            className={option(active)}
          >
            <span className={optionCode}>{c.label}</span>
            {/* contentHtml do máy chủ đã làm sạch */}
            {c.contentHtml ? <span className={choiceHtml} dangerouslySetInnerHTML={{ __html: c.contentHtml }} /> : <span>{c.content}</span>}
          </button>
        )
      })}
    </ChoiceList>
  )
}
