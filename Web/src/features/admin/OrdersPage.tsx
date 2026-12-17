import { useState } from 'react'
import { Button, DataTable, Field, FilterBar, PageHeader, Pager, SearchInput, Select, staffIcon, useListParams } from '../../components/staff'
import { PAGE_SIZE } from './api'
import { formatVnd, STATUS_BADGE } from '../checkout/format'
import { ExportCsvDialog } from './ExportCsvDialog'
import { useAdminOrders } from './ordersApi'
import { fmtTime, Loading, OrderStatusDot, RetryError } from './ui'

// FR-ADM-03, D-38: danh sách đơn cho nhân sự (order.view); đơn mới nhất trước.
export function OrdersPage() {
  const f = useListParams({ q: '', status: '', from: '', to: '' })
  const set = (k: 'status' | 'from' | 'to') => (e: { target: { value: string } }) => f.set(k, e.target.value)
  const list = useAdminOrders(f.params, f.page)
  const rows = list.data?.data ?? []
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
        <SearchInput aria-label="Tìm đơn hàng" value={f.text} onChange={(e) => f.setText(e.target.value)} placeholder="Mã đơn, email, tên" className="w-full sm:w-[230px]" />
        <Select aria-label="Trạng thái" value={f.params.status} onChange={set('status')} className="w-full sm:w-44">
          <option value="">Trạng thái</option>
          {(['PAID', 'PENDING', 'EXPIRED', 'CANCELLED'] as const).map((s) => (
            <option key={s} value={s}>
              {STATUS_BADGE[s].label}
            </option>
          ))}
        </Select>
        <Field icon={staffIcon.calendar} type="date" aria-label="Từ ngày tạo" value={f.params.from} onChange={set('from')} className="w-full sm:w-44" />
        <Field icon={staffIcon.calendar} type="date" aria-label="Đến ngày tạo" value={f.params.to} onChange={set('to')} className="w-full sm:w-44" />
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
      <Pager page={f.page} size={PAGE_SIZE} total={list.data?.total} busy={list.isPlaceholderData} onPage={f.setPage} />
      {exporting && <ExportCsvDialog onClose={() => setExporting(false)} />}
    </>
  )
}
