import { useNavigate } from 'react-router'
import bell from '../../assets/icons/bell.svg'
import { Icon } from '../../components/Icon'
import { useMarkRead, type NotificationItem } from './api'

// Chỉ nhận đường dẫn nội bộ (chống open redirect), như GradedBubble.
const isInternal = (u?: string): u is string => !!u && /^\/(?![/\\])/.test(u)

export function timeAgo(iso: string, now = Date.now()) {
  const m = Math.max(0, Math.floor((now - new Date(iso).getTime()) / 60000))
  if (m < 1) return 'Vừa xong'
  if (m < 60) return `${m} phút trước`
  if (m < 1440) return `${Math.floor(m / 60)} giờ trước`
  return `${Math.floor(m / 1440)} ngày trước`
}

export function NotificationList({ items, onNavigate }: { items: NotificationItem[]; onNavigate?: () => void }) {
  const read = useMarkRead()
  const navigate = useNavigate()
  const open = (n: NotificationItem) => {
    if (!n.readAt) read.mutate(n.id)
    onNavigate?.()
    if (isInternal(n.payload.url)) navigate(n.payload.url)
  }
  return (
    <ul className="flex flex-col gap-1">
      {items.map((n) => (
        <li key={n.id}>
          <button type="button" onClick={() => open(n)} className="flex min-h-12 w-full items-center gap-3 rounded-md px-2 py-2 text-left hover:bg-subtle">
            <span className="grid size-10 shrink-0 place-items-center rounded-sm bg-muted text-ink">
              <Icon src={bell} size={18} />
            </span>
            <span className="min-w-0 flex-1">
              <span className={`block truncate text-[15px] text-ink ${n.readAt ? 'font-semibold' : 'font-extrabold'}`}>{n.payload.title}</span>
              {n.payload.body && <span className="block truncate text-sm font-semibold text-ink-secondary">{n.payload.body}</span>}
              <span className="block text-xs font-semibold text-ink-muted">{timeAgo(n.createdAt)}</span>
            </span>
            {!n.readAt && (
              <>
                <span aria-hidden="true" className="size-2.5 shrink-0 rounded-full bg-success" />
                <span className="sr-only">Chưa đọc</span>
              </>
            )}
          </button>
        </li>
      ))}
    </ul>
  )
}
