// Nút khu vận hành (cao 36px, chạm 44px trên mobile).
//   <Button variant="primary|secondary|ghost|danger" icon={staffIcon.plus}>Thêm</Button>
//   <ButtonLink to="/x" variant="secondary">Xem</ButtonLink>
//   <IconButton aria-label="Sửa" icon={staffIcon.edit} />   (aria-label bắt buộc)
import type { ButtonHTMLAttributes, ComponentProps } from 'react'
import { Link, type LinkProps } from 'react-router'
import { Icon } from '../Icon'

export type ButtonVariant = 'primary' | 'secondary' | 'ghost' | 'danger'

const VARIANT: Record<ButtonVariant, string> = {
  primary: 'bg-brand-strong text-white shadow-edge-primary',
  secondary: 'border border-line bg-surface text-ink shadow-edge-card',
  ghost: 'text-brand-strong hover:bg-page',
  danger: 'border border-line bg-surface text-danger-fg shadow-edge-card',
}
const BASE =
  'inline-flex shrink-0 items-center justify-center gap-1.5 rounded-[8px] text-[14px] font-bold leading-none transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:pointer-events-none disabled:opacity-50'

export const buttonClass = (variant: ButtonVariant = 'secondary', className = '') =>
  `${BASE} min-h-11 px-3.5 md:min-h-9 ${VARIANT[variant]} ${className}`

interface Common {
  variant?: ButtonVariant
  icon?: string
}

export function Button({ variant, icon, className, children, type = 'button', ...rest }: Common & ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <button type={type} className={buttonClass(variant, className)} {...rest}>
      {icon && <Icon src={icon} size={16} />}
      {children}
    </button>
  )
}

// state: react-router location state (qua LinkProps).
export function ButtonLink({ variant, icon, className, children, ...rest }: Common & LinkProps) {
  return (
    <Link className={buttonClass(variant, className)} {...rest}>
      {icon && <Icon src={icon} size={16} />}
      {children}
    </Link>
  )
}

export function IconButton({ icon, className = '', ...rest }: { icon: string; 'aria-label': string } & ComponentProps<'button'>) {
  return (
    <button
      type="button"
      className={`${BASE} size-11 text-ink-secondary hover:bg-page md:size-8 ${className}`}
      {...rest}
    >
      <Icon src={icon} size={16} />
    </button>
  )
}

// Nút icon trong bảng: từ md chỉ hiện icon, rê chuột hoặc Tab tới thì hiện tên. Màn cảm ứng không rê chuột được nên dưới md hiện luôn tên.
//   <IconAction icon={staffIcon.edit} label="Sửa" aria-label="Sửa Lan" onClick={...} />   (có `to` thì là liên kết)
export function IconAction({ icon, label, to, state, variant, onClick, ...rest }: {
  icon: string
  label: string
  'aria-label': string
  to?: string
  state?: unknown
  variant?: ButtonVariant
  onClick?: () => void
}) {
  const className = buttonClass(variant, 'md:size-9 md:px-0')
  const content = (
    <>
      <Icon src={icon} size={18} />
      <span className="md:hidden">{label}</span>
    </>
  )
  return (
    <span className="group relative inline-flex">
      {to ? (
        <Link to={to} state={state} className={className} {...rest}>
          {content}
        </Link>
      ) : (
        <button type="button" onClick={onClick} className={className} {...rest}>
          {content}
        </button>
      )}
      <span
        aria-hidden="true"
        className="pointer-events-none absolute bottom-full left-1/2 z-10 mb-1.5 hidden -translate-x-1/2 whitespace-nowrap rounded-[6px] bg-ink px-2 py-1 text-xs font-bold text-white md:group-hover:block md:group-has-[:focus-visible]:block"
      >
        {label}
      </span>
    </span>
  )
}
