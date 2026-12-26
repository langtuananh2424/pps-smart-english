import { popBounce } from '../motionFx'
import { trueFalseValues } from '../../exercises/questionTypes'
import { useSfx } from '../sfx'
import type { Answer, QuestionProps } from '../types'
import { option, optionCode } from './ui'

const labels: Record<string, string> = { TRUE: 'True', FALSE: 'False', NOT_GIVEN: 'Not given', YES: 'Yes', NO: 'No' }
export const tfLabel = (code: string) => labels[code] ?? code

export const trueFalseAnswered = (v: Answer | undefined) => typeof v?.value === 'string' && v.value !== ''

export function TrueFalse({ question, value, onChange, disabled }: QuestionProps) {
  const sfx = useSfx()
  const options = trueFalseValues(question.variant)
  const statement = question.payload?.statement
  return (
    <div role="radiogroup" aria-label="Các lựa chọn" className="flex flex-col gap-3">
      {typeof statement === 'string' && statement.trim() && statement !== question.prompt && <p className="font-semibold text-ink">{statement}</p>}
      {options.map((o, i) => {
        const active = value?.value === o
        return (
          <button
            key={o}
            type="button"
            role="radio"
            aria-checked={active}
            disabled={disabled}
            onClick={(e) => {
              sfx('pop')
              popBounce(e.currentTarget)
              onChange({ value: o })
            }}
            className={option(active)}
          >
            <span className={optionCode}>{String.fromCharCode(65 + i)}</span>
            <span>{tfLabel(o)}</span>
          </button>
        )
      })}
    </div>
  )
}
