import { labelOf } from '../exercises/format'
import { CheckBar, RevealedAnswer } from '../practice/CheckBar'
import { GridTable, GroupLayoutView, isGridGroup, isInlineLayout, isHeadLayout, LayoutHead, type LayoutItem } from '../practice/layout'
import { QuestionFeedbackMotion, type QuestionFeedbackEvent } from '../practice/QuestionFeedback'
import { PromptText, QuestionMediaList } from '../practice/QuestionStem'
import { canCheckAnswer, rendererOf } from '../practice/questions/registry'
import { pillPrimary } from '../practice/questions/ui'
import type { Answer, Answers, CheckState } from '../practice/types'
import { isCheckable, isLocked } from '../practice/useCheck'
import type { Part, Section } from './types'

interface Props {
  part: Part
  answers: Answers
  flagged: Set<number>
  currentId: number
  disabled: boolean
  onChange: (questionId: number, v: Answer | undefined) => void
  onFocus: (questionId: number) => void
  retry?: {
    checks: Record<number, CheckState>
    pending: boolean
    onCheck: (questionId: number) => void
    onCheckMany?: (questionIds: number[]) => void
    lastCheck?: QuestionFeedbackEvent & { questionId: number }
    lastChecks?: Record<number, QuestionFeedbackEvent & { questionId: number }>
    totalQuestions: number
  }
}

// Cột câu hỏi (Figma 01.01): cả nhóm câu của phần đang mở, mỗi câu có số thứ tự toàn bài và renderer dùng chung với màn luyện tập.
// D-154: nhóm có bố cục (bảng, ghi chú, phiếu...) dựng một lần với ô nhập đúng chỗ; danh sách lựa chọn/bản đồ hiện ở đầu nhóm.
// D-182: Phần có nhiều section (câu trực tiếp, rồi từng nhóm con), mỗi section có chỉ dẫn và bố cục riêng.
export function QuestionsPane({ part, ...rest }: Props) {
  return <>{part.sections.map((s, i) => <SectionPane key={s.group?.id ?? `s${i}`} section={s} {...rest} />)}</>
}

function SectionPane({ section: part, answers, flagged, currentId, disabled, onChange, onFocus, retry }: Omit<Props, 'part'> & { section: Section }) {
  const last = part.first + part.questions.length
  const layout = part.group?.layout
  const inline = isInlineLayout(layout) ? layout : null
  const grid = isGridGroup(layout, part.questions) ? layout : null
  const celebrate = retry?.totalQuestions === 1
  const eventFor = (id: number) => retry?.lastChecks?.[id] ?? (retry?.lastCheck?.questionId === id ? retry.lastCheck : undefined)
  const items: LayoutItem[] = part.questions.map((q, j) => {
    const checkable = !!retry && isCheckable(q.type)
    const checkState = checkable ? retry.checks[q.id] : undefined
    return {
      question: q,
      n: part.first + j + 1,
      disabled: disabled || (checkable && (retry.pending || isLocked(checkState))),
      flagged: flagged.has(q.id),
      checkState,
      checkEvent: eventFor(q.id),
      celebrate,
    }
  })
  const inlineCheckable = inline && retry ? items.filter((i) => isCheckable(i.question.type)) : []
  const inlineUnlocked = inlineCheckable.filter((i) => !isLocked(retry?.checks[i.question.id]))
  const canCheckInline = !disabled && inlineUnlocked.length > 0 && inlineUnlocked.every((i) => canCheckAnswer(i.question, answers[i.question.id]))
  return (
    <section aria-label="Câu hỏi" className="flex flex-col gap-4 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
      <div>
        <p className="text-xs font-extrabold uppercase text-brand-strong">{part.questions.length === 1 ? `Question ${last}` : `Questions ${part.first + 1}–${last}`}</p>
        {part.group?.instruction && <p className="mt-1 text-lg font-black text-ink">{part.group.instruction}</p>}
      </div>
      {grid ? <GridTable layout={grid} questions={part.questions} first={part.first} answers={answers} disabled={disabled} onChange={onChange} onFocus={onFocus} /> : isHeadLayout(layout) && <LayoutHead layout={layout} />}
      {inline && (
        <>
          <GroupLayoutView layout={inline} items={items} answers={answers} onChange={onChange} onFocus={onFocus} anchor={(id) => `ielts-q-${id}`} />
          {retry && inlineUnlocked.length > 0 && (
            <div className="flex justify-end">
              <button
                type="button"
                onClick={() => (retry.onCheckMany ? retry.onCheckMany(inlineUnlocked.map((i) => i.question.id)) : inlineUnlocked.forEach((i) => retry.onCheck(i.question.id)))}
                disabled={!canCheckInline || retry.pending}
                className={`${pillPrimary} !h-11 !text-base`}
              >
                Kiểm tra
              </button>
            </div>
          )}
          {retry && inlineCheckable.map((i) => {
            const st = retry.checks[i.question.id]
            if (!st || st.correct || !isLocked(st)) return null
            return (
              <div key={i.question.id} className="flex flex-col gap-1">
                {inlineCheckable.length > 1 && <span className="text-sm font-extrabold text-ink-secondary">Câu {i.n}</span>}
                <RevealedAnswer state={st} question={i.question} layout={layout} />
              </div>
            )
          })}
        </>
      )}
      {!inline && !grid && part.questions.map((q, j) => {
        const { Component } = rendererOf(q.type)
        const checkable = !!retry && isCheckable(q.type)
        const state = checkable ? retry.checks[q.id] : undefined
        const event = checkable ? eventFor(q.id) : undefined
        const answer = <Component question={q} layout={layout} value={answers[q.id]} onChange={(v) => onChange(q.id, v)} checkState={state} disabled={disabled || (checkable && (retry.pending || isLocked(state)))} />
        return (
          <article
            key={q.id}
            id={`ielts-q-${q.id}`}
            aria-label={`Câu ${part.first + j + 1}`}
            onFocusCapture={() => onFocus(q.id)}
            onPointerDown={() => onFocus(q.id)}
            data-check-result={state ? (state.correct ? 'correct' : 'incorrect') : undefined}
            data-check-locked={isLocked(state) || undefined}
            className={`group/question flex flex-col gap-2 rounded-md border-[1.5px] p-3 ${q.id === currentId ? 'border-line-brand' : 'border-transparent'}`}
          >
            <div className="flex items-start gap-2 text-base font-black text-ink">
              <span className="grid size-8 shrink-0 place-items-center rounded-sm bg-subtle text-[13px] font-extrabold text-brand-strong">{part.first + j + 1}</span>
              <PromptText question={q} className="min-w-0 flex-1" />
              {flagged.has(q.id) && <span className="ml-auto text-xs font-extrabold text-amber-700">Xem lại</span>}
            </div>
            <QuestionMediaList question={q} />
            {!q.prompt && !q.promptHtml && <p className="text-sm font-semibold text-ink-secondary">{q.instruction ?? labelOf(q.type)}</p>}
            {checkable ? <div className="relative">{answer}<QuestionFeedbackMotion event={event} celebrate={celebrate} /></div> : answer}
            {checkable && <CheckBar state={state} question={q} layout={layout} canCheck={!disabled && canCheckAnswer(q, answers[q.id])} pending={retry.pending} onCheck={() => retry.onCheck(q.id)} />}
          </article>
        )
      })}
    </section>
  )
}
