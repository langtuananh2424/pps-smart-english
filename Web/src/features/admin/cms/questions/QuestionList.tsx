import { useEffect, useRef, type ReactNode } from 'react'
import { send, useCmsWrite } from './api'
import { bookNumbers } from '../../../practice/bookNumber'
import { Button, Card, RowMenu, staffIcon, type RowMenuItem } from '../../../../components/staff'
import { MoveButton } from '../staffForm'
import { hasPreview, LOOSE_ID, nextPartTitle } from './groupPreviewModel'
import { swapSort } from './ordering'
import { needsRegrade, typeLabel, type GroupView, type QuestionDetail } from './types'
import { questionTitle } from './util'

export type Selection = { k: 'q'; id: number } | { k: 'newQ'; groupId?: number | null } | { k: 'g'; id: number } | { k: 'newG'; partId?: number; title?: string }

// Nút chữ, nhẹ hơn nút có viền: lặp ở cuối mỗi bài.
const addBtn = 'min-h-11 self-start rounded-[8px] px-2 text-[15px] font-extrabold text-brand-strong hover:bg-page md:min-h-9'

interface Props {
  questions: QuestionDetail[]
  groups: GroupView[]
  sel: Selection
  onSelect: (s: Selection) => void
  onPreview?: (groupId: number) => void // D-215: xem cả bài của nhóm
}

// Cột trái (D-219): mỗi nhóm cấp trên là một bài (Ex.); việc ít dùng nằm trong menu ⋯. Đổi thứ tự bằng PATCH sortOrder từng câu (backend chưa có sắp xếp hàng loạt).
export function QuestionList({ questions, groups, sel, onSelect, onPreview }: Props) {
  const ordered = [...questions].sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id)
  const nums = bookNumbers(ordered, groups)
  const move = useCmsWrite(async ({ a, b }: { a: QuestionDetail; b: QuestionDetail }) => {
    for (const { id, sortOrder } of swapSort(ordered, a, b)) await send('PATCH', `/questions/${id}`, { sortOrder })
  })

  // Bài vừa tạo nằm cuối danh sách: cuộn tới để người soạn thấy.
  const list = useRef<HTMLElement>(null)
  const openGroup = sel.k === 'g' ? sel.id : null
  useEffect(() => {
    if (openGroup != null) list.current?.querySelector(`[data-group="${openGroup}"]`)?.scrollIntoView?.({ block: 'nearest' })
  }, [openGroup, groups.length])

  const row = (q: QuestionDetail, peers: QuestionDetail[]) => {
    const { n, label } = nums.get(q.id)!
    const name = label ? `${label} câu ${n}` : `câu ${n}` // số câu lặp giữa các Ex. nên nhãn nút kèm tên Ex.
    const i = peers.indexOf(q)
    const active = sel.k === 'q' && sel.id === q.id
    return (
      <li key={q.id} className={`flex items-center gap-1 rounded-[8px] ${active ? 'bg-subtle ring-1 ring-inset ring-brand' : 'hover:bg-page'}`}>
        <button type="button" aria-current={active} onClick={() => onSelect({ k: 'q', id: q.id })} className="flex min-h-11 min-w-0 flex-1 flex-col justify-center px-2 py-1 text-left md:min-h-9">
          <span className="truncate text-[15px] font-bold text-ink">{n}. {questionTitle(q)}</span>
          <span className="flex items-center gap-1 truncate text-[13px] font-semibold text-ink-secondary">
            {typeLabel(q.type)}
            {needsRegrade(q) && <span title="Cần chấm lại" aria-label="Cần chấm lại">⚠</span>}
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
      <li key="new" aria-current className="rounded-[8px] bg-subtle px-2 py-2 text-[15px] font-bold text-brand-strong">
        Câu mới (chưa lưu)
      </li>
    ) : null

  const group = (g: GroupView, nested = false): ReactNode => {
    const peers = ordered.filter((q) => q.groupId === g.id)
    const kids = groups.filter((c) => c.partId === g.id)
    const name = g.title || `Bài ${groups.indexOf(g) + 1}`
    const part = nextPartTitle(groups, g)
    const editing = sel.k === 'g' && sel.id === g.id
    const menu: RowMenuItem[] = [
      { label: nested ? 'Sửa thông tin phần' : 'Sửa thông tin Ex', icon: staffIcon.edit, onSelect: () => onSelect({ k: 'g', id: g.id }) },
      ...(part !== null ? [{ label: part ? `Thêm phần ${part.slice(-1)} (${part})` : 'Thêm phần', icon: staffIcon.plus, onSelect: () => onSelect({ k: 'newG', partId: g.id, title: part }) }] : []),
    ]
    return (
      <div key={g.id} data-group={g.id} className={`flex flex-col lg:scroll-mt-20 ${nested ? 'ml-2 gap-1 border-l-2 border-line pl-2' : 'rounded-[10px] border border-line-brand'} ${editing ? 'ring-2 ring-brand' : ''}`}>
        {/* Tên bài trên nền màu, mỗi bài một khung để tách hẳn nhau. */}
        <div className={`flex flex-wrap items-center gap-1 ${nested ? '' : 'rounded-t-[9px] border-b border-line-brand bg-subtle p-1.5'}`}>
          {/* Chỉ là tên: sửa qua menu ⋯ để không mở form khi lỡ bấm. */}
          <h3 className={`min-w-0 flex-auto px-2 py-1 font-black leading-snug text-brand-strong ${nested ? 'text-[15px]' : 'text-[18px]'}`}>{name}</h3>
          <span className="ml-auto flex shrink-0 items-center gap-1">
            {onPreview && hasPreview(g, groups, questions) && (
              <Button title="Xem cả bài" icon={staffIcon.preview} aria-label={`Xem cả bài ${name}`} onClick={() => onPreview(g.id)}>
                Xem
              </Button>
            )}
            <RowMenu prominent label={`Thao tác ${name}`} items={menu} />
          </span>
        </div>
        <div className={`flex flex-col gap-1 ${nested ? '' : 'p-1.5'}`}>
          <ul className="flex flex-col gap-0.5">
            {peers.map((q) => row(q, peers))}
            {draftRow(sel.k === 'newQ' && sel.groupId === g.id)}
          </ul>
          {/* Bài đã chia phần thì câu nằm trong các phần. */}
          {(kids.length === 0 || peers.length > 0) && (
            <button type="button" aria-label={`+ Thêm câu vào ${name}`} className={addBtn} onClick={() => onSelect({ k: 'newQ', groupId: g.id })}>
              + Thêm câu
            </button>
          )}
          {kids.map((c) => group(c, true))}
        </div>
      </div>
    )
  }

  const loose = ordered.filter((q) => q.groupId === null || !groups.some((g) => g.id === q.groupId))
  const looseDraft = sel.k === 'newQ' && (sel.groupId == null || !groups.some((g) => g.id === sel.groupId))
  return (
    <Card className="min-w-0 lg:sticky lg:top-4 lg:max-h-[calc(100vh-2rem)] lg:overflow-y-auto">
    <nav ref={list} aria-label="Danh sách câu" className="flex flex-col gap-4">
      {/* Ghim đầu cột: danh sách dài vẫn thấy nút. */}
      <div className="z-10 bg-surface lg:sticky lg:top-0 lg:-mx-4 lg:-mt-4 lg:border-b lg:border-line lg:px-4 lg:py-3">
        <Button variant="primary" className="w-full" onClick={() => onSelect({ k: 'newG' })}>
          + Thêm bài (Ex.)
        </Button>
      </div>
      {groups.filter((g) => g.partId == null).map((g) => group(g))}
      {(loose.length > 0 || looseDraft || groups.length === 0) && (
        <div className="flex flex-col gap-1">
          <div className="flex items-center gap-1">
            <p className="min-w-0 flex-1 px-2 text-[16px] font-extrabold text-ink">{groups.length > 0 ? 'Câu không thuộc bài nào' : 'Câu hỏi'}</p>
            {onPreview && loose.length > 0 && (
              <Button title="Xem tất cả câu này" aria-label="Xem câu không thuộc bài nào" icon={staffIcon.preview} onClick={() => onPreview(LOOSE_ID)}>
                Xem
              </Button>
            )}
          </div>
          <ul>
            {loose.map((q) => row(q, loose))}
            {draftRow(looseDraft)}
          </ul>
          <button type="button" aria-label={groups.length > 0 ? '+ Thêm câu không thuộc bài nào' : undefined} className={addBtn} onClick={() => onSelect({ k: 'newQ' })}>
            + Thêm câu
          </button>
        </div>
      )}
      {move.isError && <p role="alert" className="text-sm font-bold text-danger-fg">Không đổi được thứ tự, vui lòng thử lại.</p>}
    </nav>
    </Card>
  )
}
