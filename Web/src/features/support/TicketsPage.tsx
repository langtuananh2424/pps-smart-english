import { Link } from 'react-router'
import { BlockError, Skeleton } from '../home/BlockState'
import { formatTime, STATUS_LABEL, useMyTickets } from './api'
import { BackLink, card, Header, pillPrimary } from './ui'

// "Ticket của tôi" trong Hồ sơ (Figma 479:10962).
export function TicketsPage() {
  const q = useMyTickets()
  return (
    <div className="flex flex-col gap-5">
      <Header title="Ticket của tôi" sub="Theo dõi các lần yêu cầu hỗ trợ." />
      {q.isError ? <BlockError onRetry={() => void q.refetch()} /> : q.isPending ? <Skeleton className="h-48" /> : (
        <section className={card}>
          <h2 className="text-lg font-black text-ink">Yêu cầu hỗ trợ</h2>
          {q.data.length === 0 ? <p className="py-6 text-center font-semibold text-ink-secondary">Bạn chưa có yêu cầu nào.</p> : (
            <>
              <div aria-hidden className="hidden grid-cols-[2fr_1fr_1fr] rounded-md bg-muted px-3 py-2.5 text-xs font-extrabold text-ink-secondary md:grid"><span>Tiêu đề</span><span>Trạng thái</span><span>Cập nhật gần nhất</span></div>
              <ul>
                {q.data.map((t) => (
                  <li key={t.id} className="flex flex-col gap-1 border-b border-line px-3 py-1 text-sm font-semibold text-ink-secondary last:border-0 md:grid md:grid-cols-[2fr_1fr_1fr] md:items-center">
                    <Link to={`/ho-so/ticket/${t.id}`} className="flex min-h-11 items-center break-words font-extrabold text-ink underline-offset-2 hover:underline">{t.subject}</Link>
                    <span><span className="md:hidden">Trạng thái · </span>{STATUS_LABEL[t.status]}</span>
                    <span><span className="md:hidden">Cập nhật · </span>{formatTime(t.lastMessageAt)}</span>
                  </li>
                ))}
              </ul>
            </>
          )}
        </section>
      )}
      <div className="flex flex-wrap items-center gap-3">
        <Link to="/tro-ly-cam" className={pillPrimary}>Mở ticket</Link>
        <BackLink to="/ho-so">Về hồ sơ</BackLink>
      </div>
    </div>
  )
}
