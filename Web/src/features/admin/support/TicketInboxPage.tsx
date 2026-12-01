import { useState } from 'react'
import { Link } from 'react-router'
import { Pill } from '../../checkout/ui'
import { Loading, LoadMore, PageHead, RetryError, Section } from '../ui'
import { useTickets, type TicketRow, type TicketStatus } from './api'

export const STATUS: Record<TicketStatus, { label: string; cls: string }> = {
  OPEN: { label: 'Chờ xử lý', cls: 'bg-reward-bg text-ink' },
  IN_PROGRESS: { label: 'Đang xử lý', cls: 'bg-brand-soft text-brand-strong' },
  CLOSED: { label: 'Đã đóng', cls: 'bg-muted text-ink-secondary' },
}
const FILTERS: { value: TicketStatus | ''; label: string }[] = [
  { value: '', label: 'Tất cả' },
  { value: 'OPEN', label: STATUS.OPEN.label },
  { value: 'IN_PROGRESS', label: STATUS.IN_PROGRESS.label },
  { value: 'CLOSED', label: STATUS.CLOSED.label },
]
const COLS = 'md:grid-cols-[2fr_2fr_1fr_1fr]'

// Thời gian chờ tính từ tin gần nhất; ticket đã đóng không còn chờ.
export function waited(t: TicketRow, now = Date.now()) {
  if (t.status === 'CLOSED') return '—'
  const min = Math.max(0, Math.floor((now - Date.parse(t.lastMessageAt ?? t.createdAt)) / 60_000))
  if (min < 60) return `${min} phút`
  return min < 1440 ? `${Math.floor(min / 60)} giờ` : `${Math.floor(min / 1440)} ngày`
}

// FR-SUP-02, D-128: hộp thư ticket cho nhân viên (ticket.manage), lọc theo trạng thái.
export function TicketInboxPage() {
  const [status, setStatus] = useState<TicketStatus | ''>('')
  const list = useTickets(status)
  const rows = list.data?.pages.flatMap((p) => p.data) ?? []

  return (
    <>
      <PageHead kicker="Nhân viên hỗ trợ" title="Hộp thư ticket" sub="Theo dõi yêu cầu và thời gian chờ." />
      <div role="group" aria-label="Lọc theo trạng thái" className="flex flex-wrap gap-2">
        {FILTERS.map((f) => (
          <button
            key={f.value}
            type="button"
            aria-pressed={status === f.value}
            onClick={() => setStatus(f.value)}
            className={`inline-flex min-h-11 items-center rounded-md border px-3.5 font-extrabold ${status === f.value ? 'border-brand bg-subtle text-ink' : 'border-line-brand bg-surface text-ink-secondary'}`}
          >
            {f.label}
          </button>
        ))}
      </div>
      <Section title="Danh sách ticket">
        {list.isPending ? (
          <Loading text="Đang tải ticket…" />
        ) : list.isError ? (
          <RetryError error={list.error} onRetry={() => list.refetch()} title="Không thể tải ticket" />
        ) : rows.length === 0 ? (
          <p className="font-semibold text-ink-secondary">Không có ticket nào.</p>
        ) : (
          <>
            <div className={`hidden gap-4 rounded-sm bg-muted p-2.5 text-[15px] font-extrabold text-ink-secondary md:grid ${COLS}`} aria-hidden="true">
              <span>Ticket</span>
              <span>Học viên</span>
              <span>Trạng thái</span>
              <span>Thời gian chờ</span>
            </div>
            <ul>
              {rows.map((t) => (
                <li key={t.id} className="border-b border-line-brand last:border-b-0">
                  <Link to={`/quan-tri/ticket/${t.id}`} className={`grid min-h-11 gap-1 p-2.5 hover:bg-subtle md:items-center md:gap-4 ${COLS}`}>
                    <span className="font-extrabold text-ink">
                      #{t.id} · {t.subject}
                    </span>
                    <span className="font-semibold text-ink-secondary">{t.studentName ?? t.studentEmail}</span>
                    <span>
                      <Pill className={STATUS[t.status].cls}>{STATUS[t.status].label}</Pill>
                    </span>
                    <span className="font-semibold text-ink-secondary">{waited(t)}</span>
                  </Link>
                </li>
              ))}
            </ul>
            {list.hasNextPage && <LoadMore onClick={() => list.fetchNextPage()} busy={list.isFetchingNextPage} />}
          </>
        )}
      </Section>
    </>
  )
}
