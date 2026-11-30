import { useRef } from 'react'
import { popBounce } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, QuestionProps } from '../types'
import { answerResult, field, fieldLabel, panel, token } from './ui'

const isPunctuation = (t: string) => /^[.,!?;:…]+$/.test(t)

export const spotFixAnswered = (v: Answer | undefined) => v?.position != null && typeof v.correction === 'string' && v.correction.trim() !== ''

// Chạm trực tiếp từ sai ngay trên câu (dàn ngang, bỏ dấu câu), ô sửa luôn hiện sẵn để card không đổi kích thước.
export function SpotFix({ question, value, onChange, disabled }: QuestionProps) {
  const sfx = useSfx()
  const inputRef = useRef<HTMLInputElement>(null)
  const tokens = question.payload.tokens as string[]
  const position = value?.position as number | undefined
  const correction = typeof value?.correction === 'string' ? value.correction : ''

  return (
    <div className="flex flex-col gap-4">
      <section aria-label="Chọn từ sai" className={panel}>
        <div role="radiogroup" aria-label="Chọn từ sai" className="flex flex-wrap items-center gap-1.5">
          {tokens.map((t, i) => {
            if (isPunctuation(t)) {
              return <span key={i} aria-hidden="true" className="px-0.5 text-lg font-bold text-ink">{t}</span>
            }
            const active = position === i
            return (
              <button
                key={i}
                type="button"
                role="radio"
                aria-checked={active}
                disabled={disabled}
                onClick={(e) => {
                  sfx('pop')
                  popBounce(e.currentTarget)
                  onChange({ position: i, correction: active ? correction : '' })
                  requestAnimationFrame(() => inputRef.current?.focus())
                }}
                className={`${token(active)} border-[1.5px] ${active ? `border-brand ring-2 ring-brand/20 ${answerResult}` : 'border-transparent hover:border-line-brand'}`}
              >
                {t}
              </button>
            )
          })}
        </div>
        <p className="text-sm font-bold text-ink-secondary">
          {position != null ? `Đang chọn từ “${tokens[position]}” — nhập từ đúng bên dưới.` : 'Chạm vào từ bị sai trong câu.'}
        </p>
      </section>
      <label className={`${fieldLabel} flex flex-col gap-1.5`}>
        Sửa từ đã chọn
        <input
          ref={inputRef}
          value={correction}
          maxLength={100}
          disabled={disabled || position == null}
          placeholder={position != null ? `Sửa “${tokens[position]}” thành…` : 'Chạm một từ ở trên để sửa…'}
          onChange={(e) => position != null && onChange({ position, correction: e.target.value })}
          className={`${field} ${correction.trim() ? answerResult : ''}`}
        />
      </label>
    </div>
  )
}
