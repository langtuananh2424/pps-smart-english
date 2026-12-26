// Bảng dữ liệu khu vận hành. <table> thật; dưới md mỗi dòng thành thẻ (nhãn: giá trị).
//   <DataTable caption="Danh sách đơn" rows={orders} rowKey={(o) => o.id}
//     columns={[{ key: 'code', header: 'Mã', render: (o) => o.code },
//               { key: 'total', header: 'Tổng', numeric: true, render: (o) => vnd(o.total) }]}
//     rowHref={(o) => `/quan-tri/don-hang/${o.id}`}   // ô đầu thành link phủ cả dòng
//     onRowOpen={(o) => setViewing(o)}                 // thay rowHref khi bấm dòng thì mở hộp thoại
//     rowMenu={(o) => [{ label: 'Xem', to: … }]}       // cột ⋯ cuối dòng
//     empty={<EmptyState …/>} />
// bare: bỏ viền+bo của bảng khi đặt trong <Card flush>. selectedKey: dòng đang chọn (bg-brand-soft, aria-selected).
// rowMenu trả mảng rỗng/null cho dòng nào thì dòng đó để ô trống (không có nút ⋯).
// Cột: numeric = căn phải + đậm; center = căn giữa (thắng numeric); width = lớp Tailwind (vd 'w-32'); twoLine = dòng cao 44px.
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { RowMenu, type RowMenuItem } from './RowMenu'

export interface Column<T> {
  key: string
  header: string
  render: (row: T) => ReactNode
  numeric?: boolean
  center?: boolean
  width?: string
}

interface Props<T> {
  columns: Column<T>[]
  rows: T[]
  rowKey: (row: T) => string | number
  caption?: string
  empty?: ReactNode
  rowHref?: (row: T) => string
  rowHint?: (row: T) => string // tooltip khi rê chuột lên dòng mở được (rowHref/onRowOpen)
  onRowOpen?: (row: T) => void
  rowMenu?: (row: T) => RowMenuItem[] | null
  rowMenuLabel?: (row: T) => string
  twoLine?: boolean
  bare?: boolean
  selectedKey?: string | number | null
}

export function DataTable<T>({ columns, rows, rowKey, caption, empty, rowHref, rowHint, onRowOpen, rowMenu, rowMenuLabel, twoLine, bare, selectedKey }: Props<T>) {
  if (rows.length === 0 && empty) return <>{empty}</>
  // Mobile-first: `max-*` không sinh được vì tailwind.config có màn hình raw `land`.
  const cell = `flex items-center justify-between gap-3 px-3 py-1.5 text-[14px] font-medium text-ink md:table-cell md:py-0 ${twoLine ? 'md:h-12' : 'md:h-11'}`
  const opener = 'font-bold text-ink after:absolute after:inset-0 hover:text-brand-strong focus-visible:outline-2 focus-visible:outline-brand'
  return (
    <div className={bare ? 'bg-surface' : 'overflow-hidden rounded-[12px] border border-line bg-surface'}>
      <div className="md:overflow-x-auto">
        <table role="table" className="block w-full border-collapse text-left md:table">
          {caption && <caption className="sr-only">{caption}</caption>}
          <thead role="rowgroup" className="sr-only md:not-sr-only md:table-header-group">
            <tr role="row" className="h-[34px] bg-muted md:table-row">
              {columns.map((c) => (
                <th key={c.key} role="columnheader" scope="col" className={`px-3 text-[13px] font-bold text-ink-secondary ${c.center ? 'text-center' : c.numeric ? 'text-right' : ''} ${c.width ?? ''}`}>
                  {c.header}
                </th>
              ))}
              {rowMenu && (
                <th role="columnheader" scope="col" className="w-12 px-3">
                  <span className="sr-only">Thao tác</span>
                </th>
              )}
            </tr>
          </thead>
          <tbody role="rowgroup" className="block md:table-row-group">
            {rows.map((row) => {
              const k = rowKey(row)
              const menu = rowMenu?.(row)
              const selected = selectedKey != null && k === selectedKey
              return (
              <tr
                key={k}
                role="row"
                aria-selected={selectedKey != null ? selected : undefined}
                className={`relative border-t border-line first:border-t-0 block py-1 md:table-row md:py-0 ${selected ? 'bg-brand-soft' : 'hover:bg-page'}`}
              >
                {columns.map((c, i) => (
                  <td
                    key={c.key}
                    role="cell"
                    data-label={c.header}
                    className={`${cell} ${c.numeric ? 'font-bold' : ''} ${c.center ? 'md:text-center' : c.numeric ? 'md:text-right' : ''} ${i === 0 ? 'whitespace-nowrap pt-2.5' : 'before:text-[13px] before:font-semibold before:text-ink-muted before:content-[attr(data-label)] md:before:content-none'} md:pt-0`}
                  >
                    {i === 0 && rowHref ? (
                      <Link to={rowHref(row)} title={rowHint?.(row)} className={opener}>
                        {c.render(row)}
                      </Link>
                    ) : i === 0 && onRowOpen ? (
                      <button type="button" onClick={() => onRowOpen(row)} title={rowHint?.(row)} className={`${opener} text-left`}>
                        {c.render(row)}
                      </button>
                    ) : (
                      c.render(row)
                    )}
                  </td>
                ))}
                {rowMenu && (
                  <td role="cell" className={`${cell} relative z-10 justify-end text-right`}>
                    {menu && menu.length > 0 && <RowMenu items={menu} label={rowMenuLabel?.(row)} />}
                  </td>
                )}
              </tr>
              )
            })}
          </tbody>
        </table>
      </div>
    </div>
  )
}
