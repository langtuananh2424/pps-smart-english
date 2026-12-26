import type { GroupLayout } from '../types'
import { panel, panelTitle } from '../questions/ui'
import { CardView } from './CardView'
import { ImageStage } from './ImageStage'

// Bố cục theo danh sách (OPTIONS, MAP) và đoạn ngắn (CARD): hiện một lần ở đầu nhóm, mỗi câu tự có ô chọn riêng.
type Head = Extract<GroupLayout, { kind: 'OPTIONS' | 'MAP' | 'CARD' }>
export const isHeadLayout = (l?: GroupLayout | null): l is Head => l?.kind === 'OPTIONS' || l?.kind === 'MAP' || l?.kind === 'CARD'

export function LayoutHead({ layout }: { layout: Head }) {
  if (layout.kind === 'CARD') return <CardView layout={layout} />
  if (layout.kind === 'MAP') {
    // D-218: điểm không có x, y là chữ đã in sẵn trên ảnh, không vẽ đè.
    return (
      <section aria-label={layout.title ?? 'Bản đồ'} className={panel}>
        {layout.title && <h3 className={panelTitle}>{layout.title}</h3>}
        <ImageStage image={layout.image} alt={layout.title ?? 'Bản đồ'} markers={layout.points.flatMap((o) => (o.x == null || o.y == null ? [] : [{ key: o.id, label: o.id, x: o.x, y: o.y }]))} />
      </section>
    )
  }
  if (layout.display === 'GRID') {
    // D-202: dạng bảng, tối đa 5 lựa chọn (backend chặn), mỗi lựa chọn một cột.
    return (
      <section aria-label={layout.title ?? 'Danh sách lựa chọn'} className={panel}>
        {layout.title && <h3 className={panelTitle}>{layout.title}</h3>}
        <div className="overflow-x-auto rounded-[12px] border border-line bg-surface">
          <table className="w-full border-separate border-spacing-0 text-left text-base text-ink">
            <thead className="bg-subtle text-sm font-extrabold">
              <tr>{layout.options.map((o) => <th key={o.id} scope="col" className="border-b border-r border-line px-4 py-3 last:border-r-0">{o.id}</th>)}</tr>
            </thead>
            <tbody>
              <tr>{layout.options.map((o) => <td key={o.id} className="border-r border-line px-4 py-3 font-semibold last:border-r-0">{o.text}</td>)}</tr>
            </tbody>
          </table>
        </div>
      </section>
    )
  }
  return (
    <section aria-label={layout.title ?? 'Danh sách lựa chọn'} className={panel}>
      {layout.title && <h3 className={panelTitle}>{layout.title}</h3>}
      <ul className="flex flex-col gap-1.5">
        {layout.options.map((o) => (
          <li key={o.id} className="flex gap-2 text-base font-semibold text-ink">
            <span className="w-6 shrink-0 font-extrabold text-brand-strong">{o.id}</span>
            <span>{o.text}</span>
          </li>
        ))}
      </ul>
    </section>
  )
}
