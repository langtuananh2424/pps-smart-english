import type { ReactNode } from 'react'
import { Link } from 'react-router'

interface RootProps {
  variant?: 'root'
  title: string
  subtitle?: string
  right?: ReactNode
}

interface DetailProps {
  variant: 'detail'
  backTo: string
  backLabel?: string
  eyebrow?: string
  title: string
  right?: ReactNode
}

export type MobileHeaderProps = RootProps | DetailProps

/** Header dùng chung cho mobile (và phần đầu trang gọn); đồng nhất với chuẩn PPS Smart English. */
export function MobileHeader(props: MobileHeaderProps) {
  if (props.variant === 'detail') {
    return (
      <header className="flex items-center gap-3">
        <Link
          to={props.backTo}
          aria-label={props.backLabel ?? 'Quay lại'}
          className="grid size-11 shrink-0 place-items-center rounded-md border-[1.5px] border-line bg-surface text-xl font-black text-brand-strong"
        >
          ‹
        </Link>
        <div className="min-w-0 flex-1">
          {props.eyebrow && (
            <p className="truncate text-[11px] font-extrabold uppercase tracking-wide text-brand-strong">
              {props.eyebrow}
            </p>
          )}
          <p className="truncate text-base font-black leading-5 text-ink lg:text-lg">{props.title}</p>
        </div>
        {props.right && <div className="shrink-0">{props.right}</div>}
      </header>
    )
  }

  return (
    <header className="flex items-start justify-between gap-3 lg:items-center">
      <div className="min-w-0 flex-1">
        <h1 className="text-2xl font-black leading-[30px] text-ink lg:text-[30px] lg:leading-[38px]">{props.title}</h1>
        {props.subtitle && <p className="mt-1 text-sm font-semibold text-ink-secondary lg:text-[15px]">{props.subtitle}</p>}
      </div>
      {props.right && <div className="shrink-0">{props.right}</div>}
    </header>
  )
}
