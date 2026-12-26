import { useEffect, useRef } from 'react'
import { SectionChip, splitSection } from '../QuestionStem'
import type { Question } from '../types'
import { answerResult, field, fieldLabel } from './ui'

// Giữ cách đếm từ của cảnh báo maxWords đồng nhất với TextMatch ở backend.
export function wordCount(raw: string, dropPunct = false) {
  const text = (dropPunct ? raw.replace(/[.,!?;:]/g, '') : raw).replace(/\p{White_Space}+/gu, ' ')
  let end = text.length
  while (end > 0 && ' .,!?;:'.includes(text.charAt(end - 1))) end--
  // Chỉ gồm dấu câu thì giữ nguyên, như TextMatch
  return (end > 0 ? text.slice(0, end) : text).split(' ').filter(Boolean).length
}

const BLANK = /_{2,}/
// Đề chữ thường có đúng một chỗ trống "___": gõ ngay trong câu
export const hasInlineBlank = (q: Pick<Question, 'prompt' | 'promptHtml'>) =>
  !q.promptHtml && (q.prompt.match(/_{2,}/g)?.length ?? 0) === 1

interface TypedFieldProps {
  question: Question
  text: string
  onText: (v: string) => void
  max?: number
  dropPunct?: boolean // chép chính tả: dấu câu không tính vào số từ
  multiline?: boolean
  disabled?: boolean
  inlinePrompt?: boolean
}

// Ô gõ chữ của một chỗ trống: gõ ngay trong đề (có đúng một "___"), ô một dòng hoặc nhiều dòng (chép chính tả).
export function TypedField({ question, text, onText, max, dropPunct, multiline, disabled, inlinePrompt }: TypedFieldProps) {
  const count = max == null ? 0 : wordCount(text, dropPunct)
  const over = max != null && count > max
  const inline = inlinePrompt && hasInlineBlank(question)
  const input = useRef<HTMLInputElement>(null)
  useEffect(() => {
    // Chỉ máy có chuột: trên điện thoại tự focus sẽ bật bàn phím che đề
    if (inline && window.matchMedia?.('(pointer: fine)').matches) input.current?.focus({ preventScroll: true })
  }, [inline])
  const change = onText
  const hint = max != null && (
    <span role={over ? 'alert' : undefined} className={`text-[13px] font-semibold ${over ? 'text-red-600' : 'text-ink-muted'}`}>
      Tối đa {max} từ{over ? ` · bạn đã nhập ${count} từ, có thể bị tính sai` : ''}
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

  if (multiline) {
    return (
      <label className={`${fieldLabel} flex flex-col gap-1.5`}>
        Chép lại những gì bạn nghe được
        <textarea value={text} rows={4} maxLength={1000} disabled={disabled} onChange={(e) => change(e.target.value)} className={`${field} resize-y ${text.trim() ? answerResult : ''}`} />
        {hint}
      </label>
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
