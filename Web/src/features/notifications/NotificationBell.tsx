import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import bell from '../../assets/icons/bell.svg'
import { Icon } from '../../components/Icon'
import { stateBtnPrimary, stateBtnSecondary } from '../../components/states'
import { useMarkAllRead, useNotifications, useUnreadCount } from './api'
import { NotificationList } from './NotificationList'

const btn = 'relative grid size-11 place-items-center rounded-full border-2 border-line bg-surface text-ink shadow-edge-card'

// Chuông ở header: mobile là link tới trang đầy đủ, desktop mở popover (Figma 479:8741).
export function NotificationBell() {
  const [open, setOpen] = useState(false)
  const box = useRef<HTMLDivElement>(null)
  const count = useUnreadCount().data?.count ?? 0
  const list = useNotifications()
  const readAll = useMarkAllRead()
  const items = (list.data?.pages[0]?.data ?? []).slice(0, 8)
  const label = count > 0 ? `Thông báo, ${count} chưa đọc` : 'Thông báo'

  useEffect(() => {
    if (!open) return
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setOpen(false)
    const onDown = (e: MouseEvent) => !box.current?.contains(e.target as Node) && setOpen(false)
    document.addEventListener('keydown', onKey)
    document.addEventListener('mousedown', onDown)
    return () => {
      document.removeEventListener('keydown', onKey)
      document.removeEventListener('mousedown', onDown)
    }
  }, [open])

  const badge = count > 0 && (
    <span aria-hidden="true" className="absolute -right-1 -top-1 grid min-w-5 place-items-center rounded-full bg-danger px-1 text-xs font-extrabold leading-5 text-white">
      {count > 99 ? '99+' : count}
    </span>
  )
  return (
    <div ref={box} className="relative">
      <div className="md:hidden">
        <Link to="/thong-bao" aria-label={label} className={btn}>
          <Icon src={bell} size={20} />
          {badge}
        </Link>
      </div>
      <div className="hidden md:block">
        <button type="button" aria-label={label} aria-expanded={open} aria-haspopup="dialog" onClick={() => setOpen((o) => !o)} className={btn}>
          <Icon src={bell} size={20} />
          {badge}
        </button>
      </div>
      {open && (
        <section role="dialog" aria-label="Thông báo" className="absolute right-0 top-14 z-30 hidden w-[330px] rounded-lg border border-line-brand bg-surface p-3 shadow-edge-card md:block">
          <h2 className="px-2 text-xl font-black text-ink">Thông báo</h2>
          {items.length === 0 ? (
            <p className="px-2 py-6 text-center text-sm font-semibold text-ink-secondary">Chưa có thông báo</p>
          ) : (
            <NotificationList items={items} onNavigate={() => setOpen(false)} />
          )}
          <div className="mt-2 flex flex-wrap gap-2">
            <button type="button" disabled={count === 0 || readAll.isPending} onClick={() => readAll.mutate()} className={`${stateBtnPrimary} min-h-11 px-4 text-sm disabled:opacity-50`}>
              Đánh dấu đã đọc hết
            </button>
            <Link to="/thong-bao/cai-dat" onClick={() => setOpen(false)} className={`${stateBtnSecondary} min-h-11 px-4 text-sm`}>
              Cài đặt thông báo
            </Link>
          </div>
        </section>
      )}
    </div>
  )
}
