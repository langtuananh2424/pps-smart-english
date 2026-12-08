// Tab con đầu panel. Cuộn ngang trên mobile; mục khớp pathname có aria-current="page".
//   <SubNav label="Vận hành" items={[{ to, label, match? }]} />
// match tùy chọn cho mục gốc (vd path === '/quan-tri/cms'); mặc định khớp tiền tố đường dẫn.
import { useEffect, useRef } from 'react'
import { Link, useLocation } from 'react-router'

export interface SubNavItem {
  to: string
  label: string
  match?: (pathname: string) => boolean
}

const inPath = (path: string, base: string) => path === base || path.startsWith(`${base}/`)

export function SubNav({ label, items }: { label: string; items: SubNavItem[] }) {
  const { pathname } = useLocation()
  const nav = useRef<HTMLElement>(null)
  useEffect(() => {
    // Chỉ cuộn ngang trong nav, không kéo cả trang.
    const a = nav.current?.querySelector<HTMLElement>('[aria-current="page"]')
    if (a && nav.current) nav.current.scrollLeft = a.offsetLeft - nav.current.clientWidth / 2 + a.offsetWidth / 2
  }, [pathname])
  return (
    <nav ref={nav} aria-label={label} className="-mx-1 overflow-x-auto px-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
      <ul className="flex w-max min-w-full gap-1">
        {items.map((it) => {
          const active = it.match ? it.match(pathname) : inPath(pathname, it.to)
          return (
            <li key={it.to}>
              <Link
                to={it.to}
                aria-current={active ? 'page' : undefined}
                className={`inline-flex min-h-11 items-center whitespace-nowrap rounded-full px-3 text-[13px] font-bold md:min-h-8 ${
                  active ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary hover:bg-page'
                }`}
              >
                {it.label}
              </Link>
            </li>
          )
        })}
      </ul>
    </nav>
  )
}
