import type { ReactNode } from 'react'
import type { GroupLayout } from '../types'
import { CellText } from './CellText'
import { slotsIn, SlotText } from './slots'

export type TableViewMode = 'table' | 'cards'
interface Props {
  layout: Extract<GroupLayout, { kind: 'TABLE' }>
  cell: (slot: string) => ReactNode
  view?: TableViewMode
}

export function TableView({ layout, cell, view = 'table' }: Props) {
  // Thẻ lặp tiêu đề cột ở mỗi hàng; tiêu đề có chỗ trống thì giữ dạng bảng để mỗi ô chỉ vẽ một lần.
  if (view === 'cards' && !layout.header.some((h) => slotsIn(h).length > 0)) {
    return (
      <div className="flex flex-col gap-2.5">
        {layout.rows.map(([head = '', ...rest], r) => (
          <article key={r} className="flex flex-col gap-2 rounded-[12px] border border-line bg-surface px-4 py-3 text-base font-semibold text-ink">
            {head.trim() && <h4 className="text-lg font-black"><CellText text={head} cell={cell} /></h4>}
            {rest.map((c, i) => c.trim() && (
              <div key={i}>
                <p className="text-sm font-bold text-ink-secondary">{layout.header[i + 1]}</p>
                <div><CellText text={c} cell={cell} /></div>
              </div>
            ))}
          </article>
        ))}
      </div>
    )
  }
  return (
    // Bảng rộng hơn cột thì cuộn ngang ngay trong khung, không tràn ra ngoài.
    <div role="group" aria-label="Bảng, cuộn ngang nếu rộng" tabIndex={0} className="max-w-full overflow-x-auto overflow-y-hidden rounded-[12px] border border-line bg-surface">
      <table className="w-full border-separate border-spacing-0 text-left text-base text-ink">
        <thead className="bg-subtle text-sm font-extrabold text-ink">
          <tr>{layout.header.map((h, i) => <th key={i} scope="col" className="border-b border-r border-line px-4 py-3 first:rounded-tl-[11px] last:rounded-tr-[11px] last:border-r-0"><SlotText text={h} cell={cell} /></th>)}</tr>
        </thead>
        <tbody>
          {layout.rows.map((row, r) => (
            <tr key={r} className="even:bg-page">{row.map((c, i) => <td key={i} className={`border-r border-line px-4 py-3 align-middle font-semibold last:border-r-0 ${r > 0 ? 'border-t border-line' : ''}`}><CellText text={c} cell={cell} /></td>)}</tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
