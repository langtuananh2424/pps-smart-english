// Đầu trang: breadcrumb, tiêu đề (+ Status), phụ đề, hành động bên phải.
//   <PageHeader title="Đơn hàng" status={<Status/>} subtitle="128 đơn" actions={<Button/>}
//     breadcrumb={[{ label: 'Vận hành', to: '/quan-tri/don-hang' }, { label: 'Đơn #1' }]} />
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { listUrl } from './listParams'

export interface Crumb {
  label: string
  to?: string
}

const Chevron = ({ dir }: { dir: 'left' | 'right' }) => (
  <svg aria-hidden="true" viewBox="0 0 16 16" className="h-4 w-4 shrink-0" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round">
    <path d={dir === 'left' ? 'M10 3.5 5.5 8l4.5 4.5' : 'M6 3.5 10.5 8 6 12.5'} />
  </svg>
)

// Chữ đậm, không khung để nổi trên nền chấm; mục đầu có mũi tên quay lại để thấy ngay là link.
export function Breadcrumb({ items }: { items: Crumb[] }) {
  return (
    <nav aria-label="Đường dẫn" className="max-w-full text-[16px] font-extrabold">
      <ol className="flex flex-wrap items-center gap-1.5">
        {items.map((c, i) => (
          <li key={`${i}-${c.label}`} className="flex min-w-0 items-center gap-1.5">
            {i > 0 && (
              <span className="text-brand-strong/60">
                <Chevron dir="right" />
              </span>
            )}
            {c.to ? (
              <Link to={listUrl(c.to)} className="inline-flex items-center gap-1 rounded-full font-extrabold text-brand-strong hover:underline focus-visible:outline-2 focus-visible:outline-brand">
                {i === 0 && <Chevron dir="left" />}
                {c.label}
              </Link>
            ) : (
              <span aria-current="page" className="truncate font-extrabold text-ink">
                {c.label}
              </span>
            )}
          </li>
        ))}
      </ol>
    </nav>
  )
}

export function PageHeader({ title, status, subtitle, actions, breadcrumb }: { title: ReactNode; status?: ReactNode; subtitle?: ReactNode; actions?: ReactNode; breadcrumb?: Crumb[] }) {
  return (
    <header className="flex flex-col gap-2.5">
      {breadcrumb && <Breadcrumb items={breadcrumb} />}
      <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-2">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-3">
            <h1 className="text-[26px] font-extrabold leading-tight text-ink md:text-[32px]">{title}</h1>
            {status}
          </div>
          {subtitle && <p className="mt-2 text-[15px] text-ink-secondary">{subtitle}</p>}
        </div>
        {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
      </div>
    </header>
  )
}
