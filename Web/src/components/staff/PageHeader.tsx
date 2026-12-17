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

export function Breadcrumb({ items }: { items: Crumb[] }) {
  return (
    <nav aria-label="Đường dẫn" className="text-[14px] text-ink-secondary">
      <ol className="flex flex-wrap items-center gap-1.5">
        {items.map((c, i) => (
          <li key={`${i}-${c.label}`} className="flex items-center gap-1.5">
            {i > 0 && <span aria-hidden="true">/</span>}
            {c.to ? (
              <Link to={listUrl(c.to)} className="text-brand-strong hover:underline">
                {c.label}
              </Link>
            ) : (
              <span aria-current="page" className="text-ink">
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
    <header className="flex flex-col gap-1.5">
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
