import { useParams } from 'react-router'
import { ApiError } from '../../lib/api'
import { Card, DataTable, KeyValue, PageHeader, ButtonLink } from '../../components/staff'
import { formatVnd } from '../checkout/format'
import { useMyPermissions } from './api'
import { useAdminOrder } from './ordersApi'
import { fmtTime, Loading, OrderStatusDot, RetryError } from './ui'

const TYPE: Record<string, string> = { LEVEL: 'Gói khóa học', AI_ADDON: 'Gói lượt chấm' }
const RESULT: Record<string, string> = {
  APPLIED: 'Đã ghi nhận',
  MISMATCH: 'Sai số tiền',
  ORDER_NOT_FOUND: 'Không tìm thấy đơn',
  ORDER_CANCELLED: 'Đơn đã hủy',
  ORDER_ALREADY_PAID: 'Đơn đã thanh toán trước đó',
}
const LIST_CRUMB = { label: 'Đơn hàng', to: '/quan-tri/don-hang' }

// D-38: chi tiết đơn chỉ để xem (order.view). Không có raw_payload.
// Link "Tra cứu học viên" (FR-SUP-03) chỉ hiện khi có quyền student.view.
export function OrderDetailPage() {
  const { id = '' } = useParams()
  const q = useAdminOrder(id)
  const o = q.data
  const canLookup = useMyPermissions().data?.has('student.view')

  if (q.isPending) return <Loading text="Đang tải đơn hàng…" />
  if (q.error instanceof ApiError && q.error.status === 404) {
    return (
      <>
        <PageHeader title="Đơn hàng" breadcrumb={[LIST_CRUMB]} />
        <p role="alert" className="font-bold text-ink-secondary">
          Không tìm thấy đơn hàng.
        </p>
      </>
    )
  }
  if (q.isError || !o) return <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải đơn hàng" />

  return (
    <>
      <PageHeader
        breadcrumb={[LIST_CRUMB, { label: o.code }]}
        title={o.code}
        status={<OrderStatusDot status={o.status} />}
        subtitle={`${o.buyer.displayName ?? o.buyer.email} · ${formatVnd(o.totalVnd)} · ${fmtTime(o.createdAt)}`}
        actions={
          canLookup && (
            <ButtonLink to={`/quan-tri/hoc-vien/${o.buyer.id}`} variant="secondary">
              Tra cứu học viên
            </ButtonLink>
          )
        }
      />
      <div className="flex flex-col gap-4 lg:flex-row lg:items-start">
        <div className="flex min-w-0 flex-1 flex-col gap-4">
          <Card title="Thông tin đơn">
            <KeyValue
              items={[
                { label: 'Tổng tiền (VND)', value: formatVnd(o.totalVnd) },
                { label: 'Cổng thanh toán', value: o.provider ?? '—' },
                { label: 'Thời điểm tạo', value: fmtTime(o.createdAt) },
                { label: 'Hạn thanh toán', value: fmtTime(o.expiresAt) },
                { label: 'Thời điểm thanh toán', value: o.paidAt ? fmtTime(o.paidAt) : '' },
              ]}
            />
          </Card>
          <Card title="Sản phẩm" flush>
            <DataTable
              bare
              caption="Sản phẩm trong đơn"
              rows={o.items}
              rowKey={(i) => `${i.productName}-${i.productType}`}
              columns={[
                { key: 'name', header: 'Tên sản phẩm', render: (i) => <span className="font-bold">{i.productName}</span> },
                { key: 'type', header: 'Loại', render: (i) => TYPE[i.productType] ?? i.productType },
                { key: 'course', header: 'Khóa học kèm theo', render: (i) => i.courseTitle ?? '—' },
                { key: 'price', header: 'Giá lúc mua (VND)', numeric: true, render: (i) => formatVnd(i.priceVnd) },
              ]}
            />
          </Card>
          <Card title="Giao dịch thanh toán" flush>
            <p className="px-4 py-3 text-[13px] text-ink-secondary">Các lần cổng thanh toán gửi kết quả cho đơn này.</p>
            <DataTable
              bare
              caption="Giao dịch thanh toán"
              rows={o.transactions}
              rowKey={(t) => `${t.provider}-${t.providerRef}-${t.receivedAt}`}
              empty={<p className="px-4 py-3 font-semibold text-ink-secondary">Chưa có giao dịch nào.</p>}
              columns={[
                { key: 'at', header: 'Thời điểm nhận', render: (t) => fmtTime(t.receivedAt) },
                { key: 'provider', header: 'Cổng thanh toán', render: (t) => t.provider },
                { key: 'ref', header: 'Mã giao dịch cổng', render: (t) => <span className="break-all">{t.providerRef}</span> },
                { key: 'amount', header: 'Số tiền (VND)', numeric: true, render: (t) => formatVnd(t.amountVnd) },
                { key: 'result', header: 'Kết quả', render: (t) => RESULT[t.status] ?? t.status },
              ]}
            />
          </Card>
        </div>
        <div className="flex flex-col gap-4 lg:w-[360px] lg:shrink-0">
          <Card title="Người mua">
            <KeyValue columns={1} items={[{ label: 'Họ tên', value: o.buyer.displayName ?? '—' }, { label: 'Email', value: o.buyer.email }]} />
          </Card>
        </div>
      </div>
    </>
  )
}
