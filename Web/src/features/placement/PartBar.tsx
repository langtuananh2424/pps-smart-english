import { useEffect, useRef } from 'react'
import { isAnswered } from '../practice/questions/registry'
import { pillPrimary } from '../practice/questions/ui'
import type { Answers } from '../practice/types'
import { SKILL_TITLE } from './labels'
import type { SkillPart } from './sections'

interface Props {
  parts: SkillPart[]
  index: number
  currentId: number
  answers: Answers
  flags: number[]
  disabled: boolean
  onPart: (i: number) => void
  onQuestion: (id: number) => void
  onFlag: () => void
  nextLabel: string
  onNext: () => void
}

const TONE: Record<string, [string, string]> = { LISTENING: ['#a8380a', '#ffe9d6'], READING: ['#14607f', '#d9ecf3'], GRAMMAR: ['#6b3fa0', '#eee5f8'] }

// Thanh dưới: các Part kèm mức đã làm; Part đang mở hiện số câu; nút đánh dấu và sang Part luôn thấy, không phải cuộn hết bài.
export function PartBar({ parts, index, currentId, answers, flags, disabled, onPart, onQuestion, onFlag, nextLabel, onNext }: Props) {
  const nav = useRef<HTMLElement>(null)
  useEffect(() => {
    const el = nav.current?.querySelector<HTMLElement>('[aria-current="true"]')
    if (el && nav.current) nav.current.scrollLeft = el.offsetLeft - nav.current.offsetLeft - 4
  }, [index])
  const flagged = flags.includes(currentId)
  return (
    <footer className="flex shrink-0 items-center gap-1.5 bg-surface px-2.5 pb-[calc(0.5rem+env(safe-area-inset-bottom))] pt-2 md:gap-2.5 md:px-5">
      <nav ref={nav} aria-label="Các phần của bài" className="relative flex min-w-0 flex-1 items-center gap-1.5 overflow-x-auto p-1 [scrollbar-width:none]">
        {parts.map((p, i) => {
          const [color, bg] = TONE[p.skill] ?? TONE.LISTENING
          const ratio = p.questions.filter((q) => isAnswered(q.type, answers[q.id])).length / p.questions.length
          return (
            <span key={p.key} className="contents">
              <button
                type="button"
                disabled={disabled}
                onClick={() => onPart(i)}
                aria-current={i === index || undefined}
                style={{ color, backgroundColor: bg, backgroundImage: `linear-gradient(${color},${color})`, backgroundPosition: '0 100%', backgroundRepeat: 'no-repeat', backgroundSize: `${ratio * 100}% 6px`, boxShadow: i === index ? `inset 0 0 0 2.5px ${color}` : undefined }}
                className="h-11 shrink-0 whitespace-nowrap rounded-[14px] px-3.5 font-extrabold"
              >
                {SKILL_TITLE[p.skill] ?? p.skill} {p.no}
              </button>
              {i === index && (
                <span className="flex shrink-0 gap-[3px]">
                  {p.questions.map((q, j) => {
                    const done = isAnswered(q.type, answers[q.id])
                    const marked = flags.includes(q.id)
                    return (
                      <button
                        key={q.id}
                        type="button"
                        disabled={disabled}
                        onClick={() => onQuestion(q.id)}
                        aria-label={`Câu ${p.first + j + 1}${done ? ', đã trả lời' : ''}${marked ? ', đã đánh dấu' : ''}`}
                        aria-current={q.id === currentId ? 'step' : undefined}
                        className={`relative h-11 w-9 rounded-[10px] font-extrabold ${done ? 'bg-[var(--c)] text-white' : 'text-ink'} ${q.id === currentId ? `outline outline-[2.5px] -outline-offset-[2.5px] ${done ? 'outline-ink' : 'outline-[var(--c)]'}` : ''}`}
                      >
                        {p.first + j + 1}
                        {marked && <span aria-hidden className="absolute right-0 top-0 size-[11px] rounded-full border-2 border-white bg-[#ffc233]" />}
                      </button>
                    )
                  })}
                </span>
              )}
            </span>
          )
        })}
      </nav>
      <button type="button" disabled={disabled} aria-pressed={flagged} aria-label={flagged ? 'Bỏ dấu' : 'Đánh dấu'} onClick={onFlag} className={`flex h-11 min-w-11 shrink-0 items-center justify-center rounded-[14px] font-extrabold text-ink md:px-3.5 ${flagged ? 'bg-[#ffc233]' : 'bg-[#fff3cf]'}`}>
        <svg aria-hidden="true" viewBox="0 0 24 24" className="size-5 md:hidden" fill={flagged ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="2.2" strokeLinejoin="round"><path d="M6 3h12v18l-6-4.5L6 21z" /></svg>
        <span className="max-md:hidden">{flagged ? 'Bỏ dấu' : 'Đánh dấu'}</span>
      </button>
      <button type="button" data-next-part disabled={disabled} aria-label={nextLabel} onClick={onNext} className={`${pillPrimary} !h-11 shrink-0 !px-4 max-md:!text-sm md:!px-5`}>
        <span className="max-md:hidden">{nextLabel}</span>
        <span className="md:hidden">{index < parts.length - 1 ? 'Tiếp' : 'Xem lại'}</span>
      </button>
    </footer>
  )
}
