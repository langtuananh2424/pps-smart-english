import { Link } from 'react-router'
import { Icon } from '../../components/Icon'
import { inPath } from '../../layout/navItems'
import type { StaffGroup, StaffSubItem } from './menu'

// Mục đang mở: nền brand-strong đặc như nút chính, màu chữ và icon do .staff-active trong index.css quyết theo theme (trắng, 5.18:1 ở theme mặc định).
export const ACTIVE = 'staff-active bg-brand-strong'

export const subActive = (item: StaffSubItem, pathname: string) => (item.match ? item.match(pathname) : inPath(pathname, item.to))

function Chevron({ open }: { open: boolean }) {
  return (
    <svg
      width="16"
      height="16"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2.4"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      className={`shrink-0 transition-transform ${open ? 'rotate-90' : ''}`}
    >
      <path d="M9 6l6 6-6 6" />
    </svg>
  )
}

/** Cây cha - con dùng chung cho sidebar và menu trượt; nhóm là nút bật/tắt, trang con là link. */
export function StaffTree({
  groups,
  pathname,
  open,
  onToggle,
  idPrefix,
  onNavigate,
}: {
  groups: StaffGroup[]
  pathname: string
  open: Set<string>
  onToggle: (id: string) => void
  idPrefix: string
  onNavigate?: () => void
}) {
  return (
    <ul className="flex flex-col gap-0.5">
      {groups.map((g) => {
        const isOpen = open.has(g.id)
        const listId = `${idPrefix}-${g.id}`
        return (
          <li key={g.id}>
            <button
              type="button"
              aria-expanded={isOpen}
              aria-controls={listId}
              onClick={() => onToggle(g.id)}
              className="flex min-h-12 w-full items-center gap-2 rounded-md px-3 text-left text-[13px] font-extrabold uppercase tracking-wide text-brand-strong transition-colors hover:bg-brand-soft md:min-h-10"
            >
              <span className="min-w-0 flex-1">{g.label}</span>
              <Chevron open={isOpen} />
            </button>
            {/* hidden đặt ở div bọc: class flex của ul sẽ đè thuộc tính hidden */}
            <div id={listId} hidden={!isOpen}>
              {/* Vạch dọc bên trái để thấy rõ mục con thuộc nhóm nào. */}
              <ul className="mb-1 ml-4 flex flex-col gap-0.5 border-l-2 border-line pl-2">
                {g.items.map((sub) => {
                  const active = subActive(sub, pathname)
                  return (
                    <li key={sub.to}>
                      <Link
                        to={sub.to}
                        title={sub.desc}
                        onClick={onNavigate}
                        aria-current={active ? 'page' : undefined}
                        className={`flex min-h-12 items-center gap-3 rounded-md px-3 py-1.5 text-[15px] leading-5 transition-colors md:min-h-11 ${
                          active ? `${ACTIVE} font-bold` : 'font-semibold text-ink hover:bg-brand-soft hover:text-brand-strong'
                        }`}
                      >
                        <Icon src={sub.icon} size={20} />
                        <span className="min-w-0 flex-1">{sub.label}</span>
                      </Link>
                    </li>
                  )
                })}
              </ul>
            </div>
          </li>
        )
      })}
    </ul>
  )
}
