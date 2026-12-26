import { useParams } from 'react-router'
import { ApiError } from '../../lib/api'
import { Card, DataTable, KeyValue, PageHeader, Status, type StatusTone } from '../../components/staff'
import { formatVnd } from '../checkout/format'
import { useStudent } from './studentsApi'
import { StudentActions } from './support/StudentActions'
import { StudentTickets } from './support/StudentTickets'
import { fmtTime, Loading, OrderStatusDot, RetryError } from './ui'

const ACCOUNT: Record<string, { label: string; tone: StatusTone }> = {
  ACTIVE: { label: 'Đang hoạt động', tone: 'success' },
  LOCKED: { label: 'Bị khóa', tone: 'danger' },
  DELETED: { label: 'Đã tự xóa tài khoản', tone: 'neutral' },
}
const ENROLL: Record<string, { label: string; tone: StatusTone }> = {
  ACTIVE: { label: 'Còn hiệu lực', tone: 'success' },
  EXPIRED: { label: 'Hết hạn', tone: 'neutral' },
  REVOKED: { label: 'Đã thu hồi', tone: 'danger' },
}
const LIST_CRUMB = { label: 'Tra cứu học viên', to: '/quan-tri/hoc-vien' }
const note = (t: string) => <p className="px-4 py-3 text-[13px] text-ink-secondary">{t}</p>

// FR-SUP-03, QT-STU-02: hồ sơ học viên (khóa, hạn, đơn, lượt, ticket); thao tác hỗ trợ (cần student.support) ở StudentActions.
export function StudentProfilePage() {
  const { id = '' } = useParams()
  const q = useStudent(id)
  const d = q.data

  if (q.isPending) return <Loading text="Đang tải hồ sơ…" />
  if (q.error instanceof ApiError && q.error.status === 404) {
    return (
      <>
        <PageHeader title="Hồ sơ học viên" breadcrumb={[LIST_CRUMB]} />
        <p role="alert" className="font-bold text-ink-secondary">
          Không tìm thấy học viên.
        </p>
      </>
    )
  }
  if (q.isError || !d) return <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải hồ sơ" />

  const s = d.student
  const account = ACCOUNT[s.status] ?? { label: s.status, tone: 'neutral' as const }
  const name = s.displayName ?? s.username

  return (
    <>
      <PageHeader breadcrumb={[LIST_CRUMB, { label: name }]} title={name} status={<Status tone={account.tone}>{account.label}</Status>} />
      <div className="flex flex-col gap-4 lg:flex-row lg:items-start">
        <div className="flex min-w-0 flex-1 flex-col gap-4">
          <Card title="Thông tin tài khoản">
            <KeyValue
              items={[
                { label: 'Họ tên', value: s.displayName ?? '—' },
                { label: 'Tên đăng nhập', value: s.username },
                { label: 'Email', value: s.email ?? 'Chưa có' },
                { label: 'Xác thực email', value: !s.email ? 'Không có email' : s.emailVerified ? 'Đã xác thực' : 'Chưa xác thực' },
                { label: 'Ngày tạo', value: fmtTime(d.createdAt) },
              ]}
            />
          </Card>
          <Card title="Khóa học và hạn" flush>
            <DataTable
              bare
              caption="Khóa học và hạn"
              rows={d.enrollments}
              rowKey={(e) => e.courseId}
              empty={note('Chưa có quyền học nào.')}
              columns={[
                { key: 'course', header: 'Khóa học', render: (e) => <span className="font-bold">{e.courseTitle}</span> },
                { key: 'status', header: 'Trạng thái', render: (e) => <Status tone={ENROLL[e.status]?.tone}>{ENROLL[e.status]?.label ?? e.status}</Status> },
                { key: 'exp', header: 'Hạn', render: (e) => (e.expiresAt ? `Hạn ${fmtTime(e.expiresAt)}` : 'Không thời hạn') },
              ]}
            />
          </Card>
          <Card title="Đơn gần nhất" flush>
            <DataTable
              bare
              caption="Đơn gần nhất"
              rows={d.orders}
              rowKey={(o) => o.code}
              empty={note('Chưa có đơn hàng nào.')}
              columns={[
                { key: 'code', header: 'Mã đơn', render: (o) => <span className="font-bold">{o.code}</span> },
                { key: 'status', header: 'Trạng thái', render: (o) => <OrderStatusDot status={o.status} /> },
                { key: 'total', header: 'Tổng', numeric: true, render: (o) => formatVnd(o.totalVnd) },
                { key: 'at', header: 'Thời điểm', render: (o) => fmtTime(o.paidAt ?? o.createdAt) },
              ]}
            />
          </Card>
          <StudentTickets studentId={s.id} />
        </div>
        <div className="flex flex-col gap-4 lg:w-[360px] lg:shrink-0">
          <Card title="Ví lượt chấm" flush>
            <p className="px-4 py-3 text-[13px] font-bold text-ink">Lượt mua thêm còn lại: {d.quota.pool}</p>
            <DataTable
              bare
              caption="Hạn mức theo khóa"
              rows={d.quota.courses}
              rowKey={(c) => c.courseId}
              empty={note('Chưa có hạn mức theo khóa.')}
              columns={[
                { key: 'course', header: 'Khóa học', render: (c) => c.courseTitle },
                { key: 'left', header: 'Còn lại', numeric: true, render: (c) => `Còn ${c.remaining}/${c.quota} lượt` },
                { key: 'used', header: 'Đã dùng', numeric: true, render: (c) => c.used },
              ]}
            />
          </Card>
          <StudentActions student={d} />
        </div>
      </div>
    </>
  )
}
