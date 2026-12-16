import type { ReactNode } from 'react'
import { send, useCmsWrite } from './api'
import { bookNumbers } from '../../../practice/bookNumber'
import { Card } from '../../../../components/staff'
import { MoveButton } from '../staffForm'
import { smBtn } from './fields'
import { hasPreview } from './groupPreviewModel'
import { typeLabel, type GroupView, type QuestionDetail } from './types'
import { questionTitle } from './util'

export type Selection = { k: 'q'; id: number } | { k: 'newQ'; groupId?: number | null } | { k: 'g'; id: number } | { k: 'newG'; partId?: number }

interface Props {
  questions: QuestionDetail[]
  groups: GroupView[]
  sel: Selection
  ielts?: boolean // D-182: lồng nhóm con dưới Phần
  onSelect: (s: Selection) => void
  onPreview?: (groupId: number) => void // D-215: xem cả bài của nhóm
}

// Cột trái: nhóm và câu. Đổi thứ tự bằng PATCH sortOrder từng câu (backend chưa có sắp xếp hàng loạt).
export function QuestionList({ questions, groups, sel, ielts = false, onSelect, onPreview }: Props) {
  const ordered = [...questions].sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id)
  const nums = bookNumbers(ordered, groups)
  const move = useCmsWrite(async ({ a, b }: { a: QuestionDetail; b: QuestionDetail }) => {
    // Hai câu trùng sortOrder thì hoán đổi vị trí theo chỉ số trong danh sách để thứ tự thật sự đổi.
    const [sa, sb] = a.sortOrder === b.sortOrder ? [ordered.indexOf(b), ordered.indexOf(a)] : [b.sortOrder, a.sortOrder]
    await send('PATCH', `/questions/${a.id}`, { sortOrder: sa })
    await send('PATCH', `/questions/${b.id}`, { sortOrder: sb })
  })

  const row = (q: QuestionDetail, peers: QuestionDetail[]) => {
    const { n, label } = nums.get(q.id)!
    const name = label ? `${label} câu ${n}` : `câu ${n}` // số câu lặp giữa các Ex. nên nhãn nút kèm tên Ex.
    const i = peers.indexOf(q)
    const active = sel.k === 'q' && sel.id === q.id
    return (
      <li key={q.id} className={`flex items-center gap-1 rounded-[8px] ${active ? 'bg-subtle' : ''}`}>
        <button type="button" aria-current={active} onClick={() => onSelect({ k: 'q', id: q.id })} className="flex min-h-11 min-w-0 flex-1 flex-col justify-center px-2 py-1 text-left md:min-h-9">
          <span className="truncate text-[13px] font-bold text-ink">{n}. {questionTitle(q)}</span>
          <span className="flex items-center gap-1 truncate text-[11px] font-semibold text-ink-muted">
            {typeLabel(q.type)}
            {q.regradeRequired && <span title="Cần chấm lại" aria-label="Cần chấm lại">⚠</span>}
          </span>
        </button>
        <MoveButton dir="up" aria-label={`Đưa ${name} lên`} disabled={i === 0 || move.isPending} onClick={() => move.mutate({ a: q, b: peers[i - 1] })} />
        <MoveButton dir="down" aria-label={`Đưa ${name} xuống`} disabled={i === peers.length - 1 || move.isPending} onClick={() => move.mutate({ a: q, b: peers[i + 1] })} />
      </li>
    )
  }

  // Mục "Câu mới" hiện khi form câu mới đang mở, đúng chỗ nhóm đã chọn.
  const draftRow = (show: boolean) =>
    show ? (
      <li key="new" aria-current className="rounded-[8px] bg-subtle px-2 py-2 text-[13px] font-bold text-brand-strong">
        Câu mới (chưa lưu)
      </li>
    ) : null

  const group = (g: GroupView, nested = false): ReactNode => {
    const peers = ordered.filter((q) => q.groupId === g.id)
    const kids = groups.filter((c) => c.partId === g.id)
    return (
      <div key={g.id} className={`flex flex-col gap-1 ${nested ? 'ml-3 border-l border-line pl-2' : ''}`}>
        <div className="flex flex-wrap items-center gap-1">
          <button type="button" onClick={() => onSelect({ k: 'g', id: g.id })} className={`min-h-11 min-w-0 flex-1 rounded-[8px] px-2 text-left text-[13px] font-extrabold text-brand-strong md:min-h-9 ${sel.k === 'g' && sel.id === g.id ? 'bg-subtle' : ''}`}>
            {g.title || `Nhóm ${groups.indexOf(g) + 1}`}
          </button>
          {onPreview && hasPreview(g, groups, questions) && (
            <button type="button" aria-label={`Xem cả bài ${g.title || `Nhóm ${groups.indexOf(g) + 1}`}`} className={`${smBtn} shrink-0`} onClick={() => onPreview(g.id)}>
              Xem cả bài
            </button>
          )}
        </div>
        <button type="button" className={`${smBtn} self-start`} onClick={() => onSelect({ k: 'newQ', groupId: g.id })}>
          + Thêm câu vào nhóm
        </button>
        <ul>
          {peers.map((q) => row(q, peers))}
          {draftRow(sel.k === 'newQ' && sel.groupId === g.id)}
        </ul>
        {kids.map((c) => group(c, true))}
        {ielts && !nested && (
          <button type="button" className={`${smBtn} self-start`} onClick={() => onSelect({ k: 'newG', partId: g.id })}>
            + Thêm nhóm vào Phần
          </button>
        )}
      </div>
    )
  }

  const loose = ordered.filter((q) => q.groupId === null || !groups.some((g) => g.id === q.groupId))
  const looseDraft = sel.k === 'newQ' && (sel.groupId == null || !groups.some((g) => g.id === sel.groupId))
  return (
    <Card className="min-w-0 lg:sticky lg:top-4 lg:max-h-[calc(100vh-2rem)] lg:overflow-y-auto">
    <nav aria-label="Danh sách câu" className="flex flex-col gap-3">
      {groups.filter((g) => g.partId == null).map((g) => group(g))}
      <ul>
        {loose.map((q) => row(q, loose))}
        {draftRow(looseDraft)}
      </ul>
      {move.isError && <p role="alert" className="text-sm font-bold text-danger-fg">Không đổi được thứ tự, vui lòng thử lại.</p>}
      <div className="flex flex-wrap gap-2">
        <button type="button" className={smBtn} onClick={() => onSelect({ k: 'newQ' })}>
          + Thêm câu
        </button>
        <button type="button" className={smBtn} onClick={() => onSelect({ k: 'newG' })}>
          + Thêm nhóm
        </button>
      </div>
    </nav>
    </Card>
  )
}
