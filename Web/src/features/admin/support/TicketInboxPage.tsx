import { useState } from 'react'
import { ButtonLink, DataTable, FilterBar, PageHeader, Select, Status, staffIcon, type StatusTone } from '../../../components/staff'
import { Loading, LoadMore, RetryError } from '../ui'
import { useAssignees, useTickets, type AssigneeFilter, type TicketRow, type TicketStatus } from './api'

export const STATUS: Record<TicketStatus, { label: string; tone: StatusTone }> = {
  OPEN: { label: 'Mới', tone: 'warning' }, // D-128
  IN_PROGRESS: { label: 'Đang xử lý', tone: 'brand' },
  CLOSED: { label: 'Đã đóng', tone: 'neutral' },
}

// Thời gian chờ tính từ tin gần nhất; ticket đã đóng không còn chờ.
export function waited(t: TicketRow, now = Date.now()) {
  if (t.status === 'CLOSED') return '—'
  const min = Math.max(0, Math.floor((now - Date.parse(t.lastMessageAt ?? t.createdAt)) / 60_000))
  if (min < 60) return `${min} phút`
  return min < 1440 ? `${Math.floor(min / 60)} giờ` : `${Math.floor(min / 1440)} ngày`
}

// FR-SUP-02, D-128: hộp thư ticket cho nhân viên (ticket.manage), lọc theo trạng thái và người nhận.
export function TicketInboxPage() {
  const [status, setStatus] = useState<TicketStatus | ''>('')
  const [assignee, setAssignee] = useState<AssigneeFilter>('')
  const list = useTickets(status, assignee)
  const people = useAssignees()
  const filtered = status !== '' || assignee !== ''
  const rows = list.data?.pages.flatMap((p) => p.data) ?? []

  return (
    <>
      <PageHeader
        title="Hộp thư ticket"
        subtitle="Theo dõi yêu cầu và thời gian chờ."
        actions={<ButtonLink to="/quan-tri/ticket/cai-dat" icon={staffIcon.settings}>Cài đặt hỗ trợ</ButtonLink>}
      />
      <FilterBar>
        <Select aria-label="Trạng thái" value={status} onChange={(e) => setStatus(e.target.value as TicketStatus | '')} className="w-full sm:w-44">
          <option value="">Trạng thái</option>
          {(Object.keys(STATUS) as TicketStatus[]).map((s) => (
            <option key={s} value={s}>
              {STATUS[s].label}
            </option>
          ))}
        </Select>
        <Select aria-label="Người nhận" value={assignee} onChange={(e) => setAssignee(e.target.value as AssigneeFilter)} className="w-full sm:w-52">
          <option value="">Người nhận</option>
          <option value="me">Của tôi</option>
          <option value="none">Chưa ai nhận</option>
          {people.data?.length ? (
            <optgroup label="Nhân viên">
              {people.data.map((p) => (
                <option key={p.id} value={String(p.id)}>
                  {p.name}
                </option>
              ))}
            </optgroup>
          ) : null}
        </Select>
        {filtered && (
          <button type="button" onClick={() => { setStatus(''); setAssignee('') }} className="min-h-11 px-2 text-[13px] font-bold text-brand-strong underline md:min-h-9">
            Bỏ lọc
          </button>
        )}
      </FilterBar>
      {list.isPending ? (
        <Loading text="Đang tải ticket…" />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} title="Không thể tải ticket" />
      ) : (
        <>
          <DataTable
            caption="Danh sách ticket"
            rows={rows}
            rowKey={(t) => t.id}
            rowHref={(t) => `/quan-tri/ticket/${t.id}`}
            empty={<p className="font-semibold text-ink-secondary">{filtered ? 'Không có ticket khớp bộ lọc.' : 'Không có ticket nào.'}</p>}
            columns={[
              { key: 'ticket', header: 'Ticket', render: (t) => <span>#{t.id} · {t.subject}</span> },
              { key: 'student', header: 'Học viên', render: (t) => <span>{t.studentName ?? t.studentEmail}</span> },
              { key: 'status', header: 'Trạng thái', render: (t) => <Status tone={STATUS[t.status].tone}>{STATUS[t.status].label}</Status> },
              { key: 'assignee', header: 'Người nhận', render: (t) => t.assigneeName ?? (t.assignedTo ? 'Nhân viên' : <span className="text-ink-muted">Chưa ai nhận</span>) },
              { key: 'wait', header: 'Thời gian chờ', render: (t) => waited(t) },
            ]}
          />
          {list.hasNextPage && <LoadMore onClick={() => list.fetchNextPage()} busy={list.isFetchingNextPage} />}
        </>
      )}
    </>
  )
}
