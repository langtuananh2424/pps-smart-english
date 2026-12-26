import { useEffect, useMemo, useState } from 'react'
import { bookNumbers } from '../../../practice/bookNumber'
import { isGridGroup, isHeadLayout } from '../../../practice/layout'
import { Button } from '../../../../components/staff'
import { AdminDialog } from '../../AdminDialog'
import { useGrammarElements } from './api'
import { GroupDoc, GroupMedia, NestedSection, QuestionBlock, type PreviewCtx } from './GroupPreviewSection'
import { layoutOf, orderQuestions, previewPages, toQuestion, unitOf, withLoose, type Unit } from './groupPreviewModel'
import type { BankDetail, GroupView, QuestionDetail } from './types'

// FR-ADM-02, D-215: xem cả một Ex. (nhóm cấp trên, gộp 3A và 3B) từ nội dung ĐÃ LƯU, chỉ đọc: không tạo lượt làm, không chấm.
// Mở thì "Hiện đáp án" tắt; đổi Ex. giữ công tắc. Esc chỉ đóng cửa sổ này, không lọt xuống popup soạn câu.
export function GroupPreviewDialog({ detail, groupId, onClose, onEdit }: { detail: BankDetail; groupId: number; onClose: () => void; onEdit: (questionId: number) => void }) {
  const { questions, groups } = useMemo(() => withLoose(detail), [detail])
  const [cur, setCur] = useState(groupId)
  const [reveal, setReveal] = useState(false)
  const elements = useGrammarElements().data ?? []
  const pages = useMemo(() => previewPages(groups, questions), [groups, questions])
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

  const root = unit && (unit.group.partId ?? unit.group.id)
  const idx = pages.findIndex((p) => p.groups.some((g) => g.id === root))
  if (!unit) return null
  // Nhóm con đứng riêng thì chỉ xem nhóm đó, không kéo cả Phần.
  const page = unit.part ? null : pages[idx]
  const units = page?.title ? page.groups.map((g) => unitOf(groups, g.id)!) : [unit]
  const merged = units.length > 1
  const nameOf = (g: GroupView) => g.title || `Bài ${groups.indexOf(g) + 1}`
  const title = page?.title ?? nameOf(unit.group)
  const ctx: PreviewCtx = { nums, reveal, elements, onEdit, placement: detail.bank.purpose === 'PLACEMENT' }
  const go = (i: number) => pages[i] && setCur(pages[i].groups[0].id)

  return (
    <AdminDialog title={title} subtitle="Hiển thị nội dung đã lưu" xwide onClose={onClose}>
      <div className="flex flex-wrap items-center gap-2">
        <Button disabled={idx <= 0} onClick={() => go(idx - 1)}>Ex. trước</Button>
        <Button disabled={idx < 0 || idx >= pages.length - 1} onClick={() => go(idx + 1)}>Ex. sau</Button>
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
      <div key={units[0].group.id} className="flex min-w-0 flex-col gap-6">
        {units.map((u) =>
          merged ? (
            <section key={u.group.id} aria-label={nameOf(u.group)} className="flex min-w-0 flex-col gap-4 border-t border-line pt-4 first:border-t-0 first:pt-0">
              <h3 className="text-[17px] font-extrabold text-brand-strong">{nameOf(u.group)}</h3>
              <UnitBody unit={u} questions={questions} ctx={ctx} stacked />
            </section>
          ) : (
            <UnitBody key={u.group.id} unit={u} questions={questions} ctx={ctx} />
          ),
        )}
      </div>
    </AdminDialog>
  )
}

// stacked: nhiều phần xếp dọc thì cuộn chung cả cửa sổ, không cuộn riêng từng cột.
function UnitBody({ unit: { group, part, kids }, questions, ctx, stacked = false }: { unit: Unit; questions: QuestionDetail[]; ctx: PreviewCtx; stacked?: boolean }) {
  const own = orderQuestions(questions.filter((q) => q.groupId === group.id))
  const passage = group.passageHtml || part?.passageHtml
  const audioId = group.audioAssetId ?? part?.audioAssetId ?? null
  const grid = isGridGroup(layoutOf(group), own.map(toQuestion))
  const head = isHeadLayout(layoutOf(group)) && !grid
  const twoCols = !!passage || audioId != null || head
  const col = `flex min-w-0 flex-col gap-4 ${stacked ? '' : 'md:max-h-[max(280px,calc(100dvh-310px))] md:overflow-y-auto md:pr-1 [&>*]:shrink-0'}`
  // Bản đồ, sơ đồ thấy trọn trong cột, không phải cuộn.
  const mapFit = 'md:[&_img]:max-h-[max(220px,calc(100dvh-500px))]'

  return (
    <div className="flex min-w-0 flex-col gap-4">
      {group.instruction && <p className="whitespace-pre-line text-[15px] font-semibold text-ink-secondary">{group.instruction}</p>}
      <GroupMedia group={group} />
      <div className={twoCols ? 'grid min-w-0 gap-4 md:grid-cols-2' : 'flex flex-col gap-4'}>
        {twoCols && (
          <div className={`${col} ${head ? mapFit : ''}`}>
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
  )
}
