// Ô nhập khu vận hành (cao 36px, 44px trên mobile).
//   <SearchInput aria-label="Tìm" value onChange placeholder="Tìm đơn" />
//   <Field icon={staffIcon.calendar} type="date" aria-label="Từ ngày" />
//   <Label htmlFor="x">Tên</Label>   <Textarea id="x" rows={3} />
//   <Select aria-label="Trạng thái"><option value="">Trạng thái</option>...</Select>
import { DropdownSelect } from '../DropdownSelect'
import type { ComponentProps, InputHTMLAttributes, LabelHTMLAttributes, SelectHTMLAttributes } from 'react'
import { Icon } from '../Icon'
import { staffIcon } from './icons'

const BASE =
  'w-full rounded-[8px] border border-line-input bg-surface text-[14px] text-ink placeholder:text-ink-muted focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-brand disabled:opacity-50'
const CONTROL = `min-h-11 md:min-h-9 ${BASE}`

export function Field({ icon, className = '', ...rest }: { icon?: string } & InputHTMLAttributes<HTMLInputElement>) {
  return (
    <div className={`relative ${className}`}>
      {icon && <Icon src={icon} size={16} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-ink-muted" />}
      <input className={`${CONTROL} ${icon ? 'pl-9 pr-3' : 'px-3'}`} {...rest} />
    </div>
  )
}

export const SearchInput = (props: Omit<InputHTMLAttributes<HTMLInputElement>, 'type'>) => (
  <Field icon={staffIcon.search} type="search" {...props} />
)

export function Select({ className = '', children, ...rest }: SelectHTMLAttributes<HTMLSelectElement>) {
  return (
    <div className={`relative ${className}`}>
      <DropdownSelect className={`${CONTROL} appearance-none pl-3 pr-9`} {...rest}>
        {children}
      </DropdownSelect>
      <Icon src={staffIcon.chevronDown} size={16} className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-ink-muted" />
    </div>
  )
}

export function Textarea({ className = '', ...rest }: ComponentProps<'textarea'>) {
  return <textarea className={`min-h-16 ${BASE} px-3 py-2 ${className}`} {...rest} />
}

// labelClass: nhãn 12px dùng cho <span>/<legend>; Label thêm block + mb-1.5.
export const labelClass = 'text-[13px] font-bold text-ink'

export function Label({ className = '', ...rest }: LabelHTMLAttributes<HTMLLabelElement>) {
  return <label className={`mb-1.5 block ${labelClass} ${className}`} {...rest} />
}
