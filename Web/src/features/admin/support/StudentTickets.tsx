import { Card, DataTable, Status } from '../../../components/staff'
import { useMyPermissions } from '../api'
import { fmtTime, Loading, RetryError } from '../ui'
import { useStudentTickets } from './api'
import { STATUS } from './TicketInboxPage'

const note = (t: string) => <p className="px-4 py-3 text-[13px] text-ink-secondary">{t}</p>

// QT-STU-02, FR-SUP-03: ticket của học viên ngay trên hồ sơ. Chỉ người có ticket.manage thấy (nội dung chat là dữ liệu hỗ trợ).
export function StudentTickets({ studentId }: { studentId: number }) {
  const perms = useMyPermissions()
  const allowed = !!perms.data?.has('ticket.manage')
  const q = useStudentTickets(studentId, allowed)
  if (!allowed) return null
  const open = q.data?.filter((t) => t.status !== 'CLOSED').length ?? 0
  return (
    <Card title={q.data ? `Ticket hỗ trợ · ${open} đang mở` : 'Ticket hỗ trợ'} flush>
      {q.isPending ? (
        <div className="px-4 py-3">
          <Loading text="Đang tải ticket…" />
        </div>
      ) : q.isError ? (
        <div className="px-4 py-3">
          <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải ticket" />
        </div>
      ) : (
        <>
          <DataTable
            bare
            caption="Ticket hỗ trợ của học viên"
            rows={q.data}
            rowKey={(t) => t.id}
            rowHref={(t) => `/quan-tri/ticket/${t.id}`}
            empty={note('Học viên chưa gửi yêu cầu hỗ trợ nào.')}
            columns={[
              { key: 'ticket', header: 'Ticket', render: (t) => <span className="font-bold">#{t.id} · {t.subject}</span> },
              { key: 'status', header: 'Trạng thái', render: (t) => <Status tone={STATUS[t.status].tone}>{STATUS[t.status].label}</Status> },
              { key: 'assignee', header: 'Người nhận', render: (t) => t.assigneeName ?? (t.assignedTo ? 'Nhân viên' : 'Chưa ai nhận') },
              { key: 'at', header: 'Tin gần nhất', render: (t) => fmtTime(t.lastMessageAt ?? t.createdAt) },
            ]}
          />
          {q.data.length >= 20 && note('Đang hiện 20 ticket gần nhất.')}
        </>
      )}
    </Card>
  )
}
