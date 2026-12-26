import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { Icon } from '../../components/Icon'
import type { StaffGroup } from './menu'
import { subActive } from './StaffTree'

function RailGroup({
  group,
  pathname,
  open,
  popLeft,
  onOpen,
  onScheduleClose,
  onCloseNow,
}: {
  group: StaffGroup
  pathname: string
  open: boolean
  popLeft: boolean
  onOpen: (now?: boolean) => void
  onScheduleClose: () => void
  onCloseNow: () => void
}) {
  const active = group.match(pathname)
  return (
    <li
      className="relative"
      onMouseEnter={() => onOpen()}
      onMouseLeave={onScheduleClose}
      onFocus={() => onOpen(true)}
      onBlur={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget as Node | null)) onScheduleClose()
      }}
    >
      <Link
        to={group.items[0].to}
        title={group.label}
        aria-label={group.label}
        onClick={onCloseNow}
        aria-haspopup="true"
        aria-expanded={open}
        className={`flex min-h-12 items-center justify-center rounded-[28px] px-1 py-3 transition-colors ${
          active ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary hover:bg-brand-soft hover:text-brand-strong'
        }`}
      >
        <Icon src={group.icon} size={22} />
      </Link>

      {open && (
        <div
          role="menu"
          aria-label={group.label}
          className={`shadow-edge-card absolute top-0 z-40 w-64 rounded-lg border-[1.5px] border-line bg-surface p-2 ${
            popLeft ? 'right-full mr-2.5' : 'left-full ml-2.5'
          }`}
        >
          {/* Cầu nối vô hình để rê chuột từ thanh icon sang menu nổi không bị tắt giữa chừng */}
          <span aria-hidden="true" className={`absolute inset-y-0 w-3 ${popLeft ? '-right-3' : '-left-3'}`} />
          <p className="px-2.5 py-1.5 text-[13px] font-extrabold uppercase tracking-wide text-brand-strong">{group.label}</p>
          <ul className="flex flex-col gap-0.5">
            {group.items.map((sub) => (
              <li key={sub.to}>
                <Link
                  to={sub.to}
                  role="menuitem"
                  onClick={onCloseNow}
                  className={`block rounded-md px-2.5 py-2 transition-colors ${
                    subActive(sub, pathname) ? 'bg-brand-soft text-brand-strong' : 'text-ink hover:bg-brand-soft hover:text-brand-strong'
                  }`}
                >
                  <span className="block text-[15px] font-semibold leading-5">{sub.label}</span>
                  <span className="block text-[13px] font-medium leading-4 text-ink-secondary">{sub.desc}</span>
                </Link>
              </li>
            ))}
          </ul>
        </div>
      )}
    </li>
  )
}

/** Thanh icon khi sidebar thu gọn: rê chuột hoặc focus vào nhóm hiện menu nổi các trang con. */
export function StaffRail({ groups, pathname, popLeft }: { groups: StaffGroup[]; pathname: string; popLeft: boolean }) {
  const [openId, setOpenId] = useState<string | null>(null)
  const timer = useRef<number | null>(null)
  const ref = useRef<HTMLUListElement>(null)

  const clear = () => {
    if (timer.current !== null) window.clearTimeout(timer.current)
    timer.current = null
  }
  const open = (id: string, now?: boolean) => {
    clear()
    // Trễ 70ms để lướt chuột ngang qua không tự bật nhầm menu nổi; focus bàn phím mở ngay.
    if (now) setOpenId(id)
    else timer.current = window.setTimeout(() => setOpenId(id), 70)
  }
  const scheduleClose = () => {
    clear()
    timer.current = window.setTimeout(() => setOpenId(null), 160)
  }
  const closeNow = () => {
    clear()
    setOpenId(null)
  }

  useEffect(() => {
    closeNow()
  }, [pathname])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setOpenId(null)
    const onDown = (e: MouseEvent) => !ref.current?.contains(e.target as Node) && setOpenId(null)
    document.addEventListener('keydown', onKey)
    document.addEventListener('mousedown', onDown)
    return () => {
      document.removeEventListener('keydown', onKey)
      document.removeEventListener('mousedown', onDown)
      clear()
    }
  }, [])

  return (
    <ul ref={ref} className="flex flex-col gap-2">
      {groups.map((g) => (
        <RailGroup
          key={g.id}
          group={g}
          pathname={pathname}
          open={openId === g.id}
          popLeft={popLeft}
          onOpen={(now) => open(g.id, now)}
          onScheduleClose={scheduleClose}
          onCloseNow={closeNow}
        />
      ))}
    </ul>
  )
}
