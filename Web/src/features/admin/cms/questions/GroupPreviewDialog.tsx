import { useEffect, useMemo, useState } from 'react'
import { bookNumbers } from '../../../practice/bookNumber'
import { isGridGroup, isHeadLayout } from '../../../practice/layout'
import { Button } from '../../../../components/staff'
import { AdminDialog } from '../../AdminDialog'
import { useGrammarElements } from './api'
import { GroupDoc, GroupMedia, NestedSection, QuestionBlock, type PreviewCtx } from './GroupPreviewSection'
import { layoutOf, orderQuestions, previewRoots, toQuestion, unitOf } from './groupPreviewModel'
import type { BankDetail } from './types'

// FR-ADM-02, D-215: xem cả một Ex. (nhóm cấp trên) từ nội dung ĐÃ LƯU, chỉ đọc: không tạo lượt làm, không chấm.
// Mở thì "Hiện đáp án" tắt; đổi Ex. giữ công tắc. Esc chỉ đóng cửa sổ này, không lọt xuống popup soạn câu.
export function GroupPreviewDialog({ detail, groupId, onClose, onEdit }: { detail: BankDetail; groupId: number; onClose: () => void; onEdit: (questionId: number) => void }) {
  const { questions, groups } = detail
  const [cur, setCur] = useState(groupId)
  const [reveal, setReveal] = useState(false)
  const elements = useGrammarElements().data ?? []
  const roots = useMemo(() => previewRoots(groups, questions), [groups, questions])
  const unit = unitOf(groups, cur)
  const nums = useMemo(() => new Map([...bookNumbers(orderQuestions(questions), groups)].map(([id, x]) => [id, x.n])), [groups, questions])

  // Chặn ở capture: Esc, Tab chỉ thuộc cửa sổ này, không đóng popup bên dưới.
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return
      e.stopPropagation()
      onClose()
    }
    window.addEventListener('keydown', onKey, true)
    return () => window.removeEventListener('keydown', onKey, true)
  }, [onClose])

  if (!unit) return null
  const { group, part, kids } = unit
  const ctx: PreviewCtx = { nums, reveal, elements, onEdit }
  const own = orderQuestions(questions.filter((q) => q.groupId === group.id))
  const idx = roots.findIndex((g) => g.id === (group.partId ?? group.id))
  const passage = group.passageHtml || part?.passageHtml
  const audioId = group.audioAssetId ?? part?.audioAssetId ?? null
  const grid = isGridGroup(layoutOf(group), own.map(toQuestion))
  const head = isHeadLayout(layoutOf(group)) && !grid
  const twoCols = !!passage || audioId != null || head
  const title = group.title || `Nhóm ${groups.indexOf(group) + 1}`
  const go = (i: number) => roots[i] && setCur(roots[i].id)
  const col = 'flex min-w-0 flex-col gap-4 md:max-h-[max(280px,calc(100dvh-360px))] md:overflow-y-auto md:pr-1 [&>*]:shrink-0'

  return (
    <AdminDialog title={title} subtitle="Hiển thị nội dung đã lưu" xwide onClose={onClose}>
      <div className="flex flex-wrap items-center gap-2">
        <Button disabled={idx <= 0} onClick={() => go(idx - 1)}>Ex. trước</Button>
        <Button disabled={idx < 0 || idx >= roots.length - 1} onClick={() => go(idx + 1)}>Ex. sau</Button>
        <button
          type="button"
          role="switch"
          aria-checked={reveal}
          onClick={() => setReveal((v) => !v)}
          className="ml-auto inline-flex min-h-11 items-center gap-2 rounded-[8px] px-2 text-[14px] font-bold text-ink md:min-h-9"
        >
          <span aria-hidden className={`relative h-6 w-10 rounded-full transition-colors ${reveal ? 'bg-brand' : 'bg-line'}`}>
            <span className={`absolute top-0.5 size-5 rounded-full bg-surface shadow transition-all ${reveal ? 'left-[18px]' : 'left-0.5'}`} />
          </span>
          Hiện đáp án
        </button>
      </div>
      {/* key: đổi Ex. thì dựng lại, cuộn về đầu và dừng audio cũ */}
      <div key={group.id} className="flex min-w-0 flex-col gap-4">
        {group.instruction && <p className="whitespace-pre-line text-[15px] font-semibold text-ink-secondary">{group.instruction}</p>}
        <GroupMedia group={group} />
        <div className={twoCols ? 'grid min-w-0 gap-4 md:grid-cols-2' : 'flex flex-col gap-4'}>
          {twoCols && (
            <div className={col}>
              <GroupDoc group={group} passage={passage} audioId={audioId} head={head} />
            </div>
          )}
          <div className={col}>
            {own.length > 0 && <QuestionBlock group={group} questions={own} ctx={ctx} />}
            {kids.map((c) => (
              <NestedSection key={c.id} group={c} questions={orderQuestions(questions.filter((q) => q.groupId === c.id))} ctx={ctx} />
            ))}
          </div>
        </div>
      </div>
    </AdminDialog>
  )
}
