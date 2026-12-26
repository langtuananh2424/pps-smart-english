import { Link } from 'react-router'
import { EmptyState, LoadError, LoadingState, stateBtnPrimary, stateBtnSecondary } from '../../components/states'
import { useMarkAllRead, useNotifications, useUnreadCount } from './api'
import { NotificationList } from './NotificationList'

// FR-RET-03: trang danh sách thông báo (mobile mở thẳng, desktop dùng popover ở chuông).
export function NotificationsPage() {
  const q = useNotifications()
  const unread = useUnreadCount().data?.count ?? 0
  const readAll = useMarkAllRead()
  const items = q.data?.pages.flatMap((p) => p.data) ?? []
  return (
    <section className="mx-auto max-w-3xl">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-[28px] font-black leading-9 text-ink">Thông báo</h1>
        <div className="flex gap-2">
          <button type="button" disabled={unread === 0 || readAll.isPending} onClick={() => readAll.mutate()} className={`${stateBtnPrimary} disabled:opacity-50`}>
            Đánh dấu đã đọc hết
          </button>
          <Link to="/thong-bao/cai-dat" className={stateBtnSecondary}>Cài đặt thông báo</Link>
        </div>
      </div>
      <div className="mt-5">
        {q.isPending ? (
          <LoadingState />
        ) : q.isError ? (
          <LoadError error={q.error} onRetry={() => q.refetch()} />
        ) : items.length === 0 ? (
          <EmptyState title="Chưa có thông báo" hint="Tin mới về bài chấm, lớp học và nhắc học sẽ hiện ở đây." />
        ) : (
          <>
            <NotificationList items={items} />
            {q.hasNextPage && (
              <button type="button" disabled={q.isFetchingNextPage} onClick={() => q.fetchNextPage()} className={`${stateBtnSecondary} mx-auto mt-4 flex disabled:opacity-60`}>
                {q.isFetchingNextPage ? 'Đang tải...' : 'Xem thêm'}
              </button>
            )}
          </>
        )}
      </div>
    </section>
  )
}
