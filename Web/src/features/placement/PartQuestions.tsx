import type { Section } from '../ielts/types'
import { labelOf } from '../exercises/format'
import { GridTable, GroupLayoutView, isGridGroup, isHeadLayout, isInlineLayout, LayoutHead, type LayoutItem } from '../practice/layout'
import { PromptText, QuestionMediaList } from '../practice/QuestionStem'
import { rendererOf } from '../practice/questions/registry'
import type { Answer, Answers } from '../practice/types'
import type { SkillPart } from './sections'

export interface PartQuestionsProps {
  part: SkillPart
  answers: Answers
  flags: number[]
  disabled: boolean
  tableView: 'table' | 'cards'
  onToggleView?: () => void // chỉ có ở màn hẹp
  onChange: (questionId: number, v: Answer | undefined) => void
  onFocus: (questionId: number) => void
}

const Instruction = ({ text }: { text?: string | null }) => (text ? <p className="mb-3 whitespace-pre-line font-bold text-ink">{text}</p> : null)

export function PartQuestions(props: PartQuestionsProps) {
  const { part } = props
  return (
    <>
      <Instruction text={part.group?.instruction} />
      {part.sections.map((s, i) => <SectionView key={s.group?.id ?? `s${i}`} section={s} {...props} />)}
    </>
  )
}

function SectionView({ section, part, answers, flags, disabled, tableView, onToggleView, onChange, onFocus }: PartQuestionsProps & { section: Section }) {
  const layout = section.group?.layout
  const inline = isInlineLayout(layout) ? layout : null
  const grid = isGridGroup(layout, section.questions) ? layout : null
  const head = !grid && isHeadLayout(layout) ? layout : null
  const card = head?.kind === 'CARD' ? head : null
  const n = (j: number) => section.first + j + 1
  const items: LayoutItem[] = section.questions.map((q, j) => ({ question: q, n: n(j), disabled, flagged: flags.includes(q.id) }))
  const board = inline?.kind === 'TABLE' || inline?.kind === 'FORM'

  const articles = !inline && !grid && section.questions.map((q, j) => {
    const { Component } = rendererOf(q.type)
    return (
      <article
        key={q.id}
        id={`pl-q-${q.id}`}
        aria-label={`Câu ${n(j)}`}
        data-type={q.type}
        onFocusCapture={() => onFocus(q.id)}
        onPointerDown={() => onFocus(q.id)}
        className="flex flex-col gap-2.5 py-3.5 [&+article]:border-t-[1.5px] [&+article]:border-[var(--ln)]"
      >
        <div className="flex items-start gap-2.5 font-extrabold text-ink">
          <span className={`pps-n grid size-7 shrink-0 place-items-center rounded-full bg-surface text-sm font-black text-[var(--ct)] ${flags.includes(q.id) ? 'ring-[3px] ring-[#ffc233]' : ''}`}>{n(j)}</span>
          <div className="min-w-0 flex-1">
            {q.instruction && <p className="whitespace-pre-line text-sm font-semibold text-ink-secondary">{q.instruction}</p>}
            <PromptText question={q} className="whitespace-pre-line" />
            {!q.prompt && !q.promptHtml && !q.instruction && <p>{labelOf(q.type)}</p>}
          </div>
        </div>
        <QuestionMediaList question={q} />
        <Component question={q} layout={layout} value={answers[q.id]} onChange={(v) => onChange(q.id, v)} disabled={disabled} />
      </article>
    )
  })

  const view = inline && (
    <GroupLayoutView layout={inline} items={items} answers={answers} onChange={onChange} onFocus={onFocus} anchor={(id) => `pl-q-${id}`} tableView={tableView} />
  )

  return (
    <div className="mb-2">
      {section.group !== part.group && <Instruction text={section.group?.instruction} />}
      {grid && <GridTable layout={grid} questions={section.questions} first={section.first} answers={answers} disabled={disabled} onChange={onChange} onFocus={onFocus} />}
      {head && !card && <LayoutHead layout={head} />}
      {inline?.kind === 'TABLE' && onToggleView && (
        <button type="button" onClick={onToggleView} className="min-h-11 font-extrabold text-[var(--ct)] underline underline-offset-4">
          {tableView === 'cards' ? 'Xem dạng bảng' : 'Xem dạng thẻ'}
        </button>
      )}
      {board ? <div className="pps-board">{view}</div> : view}
      {card ? (
        // Đoạn ngắn đặt cạnh câu hỏi của nó; màn hẹp thì ngay trên.
        <div className="grid items-center gap-4 border-b-2 border-dashed border-[var(--ln)] py-5 md:grid-cols-[minmax(0,5fr)_minmax(0,6fr)] md:gap-7">
          <LayoutHead layout={card} />
          <div>{articles}</div>
        </div>
      ) : articles}
    </div>
  )
}
