import { useEffect, useRef } from 'react'
import { SectionChip, splitSection } from '../QuestionStem'
import type { Answer, Question, QuestionProps } from '../types'
import { answerResult, field, fieldLabel } from './ui'

const textOf = (v: Answer | undefined) => String(v?.text ?? '')
export const wordCount = (s: string) => s.trim().split(/\s+/).filter(Boolean).length

export const fillTextAnswered = (v: Answer | undefined) => textOf(v).trim() !== ''

const BLANK = /_{2,}/
// Đề chữ thường có đúng một chỗ trống "___": gõ ngay trong câu
export const hasInlineBlank = (q: Pick<Question, 'prompt' | 'promptHtml'>) =>
  !q.promptHtml && (q.prompt.match(/_{2,}/g)?.length ?? 0) === 1

export function FillText({ question, value, onChange, disabled, inlinePrompt }: QuestionProps) {
  const text = textOf(value)
  const max = question.payload?.maxWords as number | undefined
  const over = max != null && wordCount(text) > max
  const inline = inlinePrompt && hasInlineBlank(question)
  const input = useRef<HTMLInputElement>(null)
  useEffect(() => {
    // Chỉ máy có chuột: trên điện thoại tự focus sẽ bật bàn phím che đề
    if (inline && window.matchMedia?.('(pointer: fine)').matches) input.current?.focus({ preventScroll: true })
  }, [inline])
  const change = (v: string) => onChange(v.trim() ? { text: v } : undefined)
  const hint = max != null && (
    <span role={over ? 'alert' : undefined} className={`text-[13px] font-semibold ${over ? 'text-red-600' : 'text-ink-muted'}`}>
      Tối đa {max} từ{over ? ` · bạn đã nhập ${wordCount(text)} từ, có thể bị tính sai` : ''}
    </span>
  )

  if (inline) {
    const [section, prompt] = splitSection(question.prompt)
    const m = BLANK.exec(prompt)!
    return (
      <div className="flex flex-col gap-2">
        {section && <SectionChip label={section} />}
        <p className="text-lg font-black leading-[1.9] text-ink md:text-2xl md:leading-[1.8]">
          {prompt.slice(0, m.index)}
          <input
            ref={input}
            value={text}
            disabled={disabled}
            maxLength={200}
            aria-label="Chỗ trống"
            data-enter-submit
            autoComplete="off"
            spellCheck={false}
            onChange={(e) => change(e.target.value)}
            style={{ width: `${Math.max(6, text.length + 2)}ch` }}
            className={`mx-1 inline-block max-w-full rounded-[10px] border-2 border-dashed border-brand bg-brand-soft px-2 py-0.5 align-baseline text-[0.9em] font-extrabold leading-normal text-brand-strong outline-none focus-visible:outline-none focus:border-solid disabled:opacity-100 ${text.trim() ? answerResult : 'focus-halo-pulse'}`}
          />
          {prompt.slice(m.index + m[0].length)}
        </p>
        {hint}
      </div>
    )
  }

  return (
    <label className={`${fieldLabel} flex flex-col gap-1.5`}>
      Câu trả lời của bạn
      <input value={text} disabled={disabled} maxLength={200} data-enter-submit placeholder="Nhập câu trả lời…" onChange={(e) => change(e.target.value)} className={`${field} ${text.trim() ? answerResult : ''}`} />
      {hint}
    </label>
  )
}
