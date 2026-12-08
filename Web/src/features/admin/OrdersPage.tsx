import { useState } from 'react'
import { Button, DataTable, Field, FilterBar, PageHeader, SearchInput, Select, staffIcon } from '../../components/staff'
import { formatVnd, STATUS_BADGE } from '../checkout/format'
import { ExportCsvDialog } from './ExportCsvDialog'
import { useAdminOrders, type OrderFilters } from './ordersApi'
import { useDebounced } from './useDebounced'
import { fmtTime, Loading, LoadMore, OrderStatusDot, RetryError } from './ui'

// FR-ADM-03, D-38: danh sách đơn cho nhân sự (order.view); đơn mới nhất trước.
export function OrdersPage() {
  const [f, setF] = useState<OrderFilters>({ status: '', from: '', to: '', email: '' })
  const set = (k: keyof OrderFilters) => (e: { target: { value: string } }) => setF((s) => ({ ...s, [k]: e.target.value }))
  const d = useDebounced(f)
  const list = useAdminOrders({ ...d, email: d.email.trim() })
  const rows = list.data?.pages.flatMap((p) => p.data) ?? []
  const [exporting, setExporting] = useState(false)

  return (
    <>
      <PageHeader title="Đơn hàng" subtitle="Đơn mới nhất trước." />
      <FilterBar
        actions={
          <Button icon={staffIcon.download} onClick={() => setExporting(true)}>
            Xuất CSV
          </Button>
        }
      >
        <SearchInput aria-label="Email người mua" value={f.email} onChange={set('email')} placeholder="Tìm email" className="w-full sm:w-[260px]" />
        <Select aria-label="Trạng thái" value={f.status} onChange={set('status')} className="w-full sm:w-44">
          <option value="">Trạng thái</option>
          {(['PAID', 'PENDING', 'EXPIRED', 'CANCELLED'] as const).map((s) => (
            <option key={s} value={s}>
              {STATUS_BADGE[s].label}
            </option>
          ))}
        </Select>
        <Field icon={staffIcon.calendar} type="date" aria-label="Từ ngày tạo" value={f.from} onChange={set('from')} className="w-full sm:w-44" />
        <Field icon={staffIcon.calendar} type="date" aria-label="Đến ngày tạo" value={f.to} onChange={set('to')} className="w-full sm:w-44" />
      </FilterBar>
      <p className="-mt-2 text-xs text-ink-muted">Khoảng ngày tạo đơn tính cả ngày bắt đầu và ngày kết thúc.</p>

      {list.isPending ? (
        <Loading text="Đang tải đơn hàng…" />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} title="Không thể tải đơn hàng" />
      ) : (
        <DataTable
          caption="Đơn hàng"
          rows={rows}
          rowKey={(o) => o.id}
          rowHref={(o) => `/quan-tri/don-hang/${o.id}`}
          twoLine
          empty={<p className="font-semibold text-ink-secondary">Không có đơn hàng nào khớp bộ lọc.</p>}
          columns={[
            { key: 'code', header: 'Mã đơn', render: (o) => o.code },
            {
              key: 'buyer',
              header: 'Người mua',
              render: (o) => (
                <span className="flex min-w-0 flex-col leading-tight">
                  {o.displayName && <span className="truncate font-bold text-ink">{o.displayName}</span>}
                  <span title={o.email} className="truncate text-xs text-ink-secondary">{o.email}</span>
                </span>
              ),
            },
            { key: 'total', header: 'Tổng (VND)', numeric: true, render: (o) => formatVnd(o.totalVnd) },
            { key: 'created', header: 'Tạo lúc', render: (o) => fmtTime(o.createdAt) },
            { key: 'paid', header: 'Thanh toán lúc', render: (o) => fmtTime(o.paidAt) },
            { key: 'status', header: 'Trạng thái', render: (o) => <OrderStatusDot status={o.status} /> },
          ]}
        />
      )}
      {list.hasNextPage && <LoadMore onClick={() => list.fetchNextPage()} busy={list.isFetchingNextPage} />}
      {exporting && <ExportCsvDialog onClose={() => setExporting(false)} />}
    </>
  )
}
