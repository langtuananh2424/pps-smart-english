import { labelOf } from '../../../exercises/format'
import { GroupVideo } from '../../../practice/GroupVideo'
import { GridTable, GroupLayoutView, isGridGroup, isHeadLayout, isInlineLayout, LayoutHead } from '../../../practice/layout'
import { GroupPassage } from '../../../practice/GroupPassage'
import { PromptText, QuestionMediaList } from '../../../practice/QuestionStem'
import { rendererOf } from '../../../practice/questions/registry'
import type { BankGroup } from '../../../practice/types'
import { GroupAudio } from './GroupAudio'
import { answerText, layoutOf, NO_KEY, toQuestion } from './groupPreviewModel'
import { fromDetail } from './draft'
import { QuestionBody } from './QuestionBody'
import type { GrammarElement, GroupView, QuestionDetail } from './types'

export interface PreviewCtx {
  placement?: boolean // đề đầu vào: Viết do giáo viên chấm
  nums: Map<number, number>
  reveal: boolean
  elements: GrammarElement[]
  onEdit: (questionId: number) => void
}

const noop = () => {}
// Dạng mà renderer học viên cần lượt làm: dùng khung chỉ đọc riêng.
const FORM_ONLY = new Set(['WRITING', 'SPEAKING', 'SPEAKING_REFLEX', 'REFLEX_CLIP', 'REWRITE'])
const editBtn = 'min-h-11 self-start rounded-[8px] border border-line bg-surface px-3 text-[14px] font-bold text-brand-strong hover:bg-page md:min-h-9'

// Nhóm không có chỗ cho lượt làm nên video chỉ nhúng được khi là YouTube.
export function GroupMedia({ group }: { group: GroupView }) {
  if (group.videoYoutubeId) return <GroupVideo group={{ id: group.id, title: group.title, instruction: null, passageHtml: null, sortOrder: 0, hasAudio: false, audioDurationMs: null, videoYoutubeId: group.videoYoutubeId } as BankGroup} />
  if (group.videoAssetId != null) return <p className="text-sm font-semibold text-ink-secondary">Nhóm này có video, xem ở form nhóm.</p>
  return null
}

// Tài liệu chung của nhóm: audio, bài đọc, danh sách lựa chọn/bản đồ.
export function GroupDoc({ group, passage, audioId, head }: { group: GroupView; passage?: string | null; audioId?: number | null; head: boolean }) {
  const layout = layoutOf(group)
  return (
    <>
      {audioId != null && <GroupAudio assetId={audioId} />}
      {passage && <GroupPassage group={{ title: 'Bài đọc', passageHtml: passage }} />}
      {head && isHeadLayout(layout) && <LayoutHead layout={layout} />}
    </>
  )
}

function EditButton({ n, id, ctx }: { n: number; id: number; ctx: PreviewCtx }) {
  return (
    <button type="button" aria-label={`Sửa câu ${n}`} onClick={() => ctx.onEdit(id)} className={editBtn}>
      Sửa câu {n}
    </button>
  )
}

function AnswerLine({ d, ctx, group }: { d: QuestionDetail; ctx: PreviewCtx; group?: GroupView }) {
  const name = (c: string) => ctx.elements.find((e) => e.code === c)?.name ?? c
  const text = answerText(d, toQuestion(d), group ? layoutOf(group) : null, name)
  return (
    <div className="flex flex-col gap-1 rounded-md bg-subtle px-3 py-2 text-sm font-semibold text-ink">
      {text === NO_KEY ? <p>{NO_KEY}</p> : <p><span className="font-extrabold">Đáp án đúng:</span> {text ?? 'Chưa nhập đáp án'}</p>}
      {d.explanation && <p><span className="font-extrabold">Giải thích:</span> {d.explanation}</p>}
    </div>
  )
}

// Các câu của một nhóm: bố cục có chỗ trống vẽ một lần, còn lại mỗi câu một khối. Mọi ô bị khóa.
export function QuestionBlock({ group, questions, ctx }: { group: GroupView; questions: QuestionDetail[]; ctx: PreviewCtx }) {
  const layout = layoutOf(group)
  const qs = questions.map(toQuestion)
  const n = (d: QuestionDetail) => ctx.nums.get(d.id) ?? 0
  const foot = (d: QuestionDetail) => (
    <li key={d.id} aria-label={`Câu ${n(d)}`} className="flex flex-col gap-1.5">
      <span className="text-sm font-extrabold text-ink-secondary">Câu {n(d)}</span>
      {ctx.reveal && <AnswerLine d={d} ctx={ctx} group={group} />}
      <EditButton n={n(d)} id={d.id} ctx={ctx} />
    </li>
  )
  if (isInlineLayout(layout) || isGridGroup(layout, qs)) {
    return (
      <div className="flex flex-col gap-3">
        {isInlineLayout(layout) ? (
          <GroupLayoutView layout={layout} items={qs.map((q) => ({ question: q, n: ctx.nums.get(q.id) ?? 0, disabled: true }))} answers={{}} onChange={noop} />
        ) : (
          isGridGroup(layout, qs) && <GridTable layout={layout} questions={qs} first={(ctx.nums.get(qs[0].id) ?? 1) - 1} answers={{}} disabled onChange={noop} />
        )}
        <ul className="flex flex-col gap-3">{questions.map(foot)}</ul>
      </div>
    )
  }
  return (
    <div className="flex flex-col gap-3">
      {questions.map((d, i) => {
        const q = qs[i]
        const { Component } = rendererOf(q.type)
        return (
          <article key={d.id} aria-label={`Câu ${n(d)}`} className="flex flex-col gap-2 rounded-md border-[1.5px] border-line p-3">
            <div className="flex items-start gap-2 text-base font-black text-ink">
              <span className="grid size-8 shrink-0 place-items-center rounded-sm bg-subtle text-[13px] font-extrabold text-brand-strong">{n(d)}</span>
              <PromptText question={q} className="min-w-0 flex-1" />
            </div>
            <QuestionMediaList question={q} />
            {!q.prompt && !q.promptHtml && <p className="text-sm font-semibold text-ink-secondary">{q.instruction ?? labelOf(q.type)}</p>}
            {FORM_ONLY.has(q.type) ? (
              <div className="flex flex-col gap-2"><QuestionBody d={fromDetail(d)} elements={ctx.elements} placement={ctx.placement} /></div>
            ) : (
              <Component question={q} layout={layout} value={undefined} onChange={noop} disabled />
            )}
            {ctx.reveal && <AnswerLine d={d} ctx={ctx} group={group} />}
            <EditButton n={n(d)} id={d.id} ctx={ctx} />
          </article>
        )
      })}
    </div>
  )
}

// Nhóm con của Phần: chỉ dẫn riêng, tài liệu riêng (nếu có) rồi các câu.
export function NestedSection({ group, questions, ctx }: { group: GroupView; questions: QuestionDetail[]; ctx: PreviewCtx }) {
  if (questions.length === 0) return null
  const grid = isGridGroup(layoutOf(group), questions.map(toQuestion))
  return (
    <section aria-label={group.title || 'Nhóm con'} className="flex flex-col gap-3 border-t border-line pt-4">
      <h3 className="text-base font-extrabold text-ink">{group.title}</h3>
      {group.instruction && <p className="whitespace-pre-line text-[15px] font-semibold text-ink-secondary">{group.instruction}</p>}
      <GroupMedia group={group} />
      <GroupDoc group={group} passage={group.passageHtml} audioId={group.audioAssetId} head={!grid} />
      <QuestionBlock group={group} questions={questions} ctx={ctx} />
    </section>
  )
}
