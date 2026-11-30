import type { ReactNode } from 'react'
import type { FieldError, UseFormRegisterReturn } from 'react-hook-form'
import { Link } from 'react-router'
import { inputCls, labelCls } from '../admin/ui'
import { ApiError } from '../../lib/api'
import type { ClassRow } from './api'

export const GV = '/giao-vu'
export const classPath = (id: number, sub = '') => `${GV}/lop/${id}${sub}`
export const isFull = (c: Pick<ClassRow, 'activeMembers' | 'capacity'>) => c.activeMembers >= c.capacity
export const fmtDate = (v: string | null | undefined) => (v ? new Date(v).toLocaleDateString('vi-VN') : '—')
export const MEMBER_STATUS: Record<string, string> = { ACTIVE: 'Đang học', TRANSFERRED: 'Đã chuyển lớp', WITHDRAWN: 'Đã rút', COMPLETED: 'Đã học xong' }

interface FieldProps {
  id: string
  label: string
  reg: UseFormRegisterReturn
  error?: FieldError
  type?: string
  placeholder?: string
  children?: ReactNode // có children thì là ô chọn (select)
}

// Ô nhập hoặc ô chọn kèm nhãn và lỗi theo field (FieldText của admin không có type/select).
export function Field({ id, label, reg, error, type = 'text', placeholder, children }: FieldProps) {
  const common = { id, 'aria-invalid': !!error, 'aria-describedby': error ? `${id}-err` : undefined, className: inputCls, ...reg }
  return (
    <div className="flex min-w-0 flex-col gap-2">
      <label htmlFor={id} className={labelCls}>
        {label}
      </label>
      {children ? <select {...common}>{children}</select> : <input type={type} placeholder={placeholder} {...common} />}
      {error && (
        <p id={`${id}-err`} role="alert" className="text-sm font-bold text-danger-fg">
          {error.message}
        </p>
      )}
    </div>
  )
}

// Hai thẻ chọn Online/Offline (Figma gv-edit).
export function ModePick({ reg }: { reg: UseFormRegisterReturn }) {
  return (
    <fieldset className="grid gap-3 sm:grid-cols-2">
      <legend className="sr-only">Hình thức</legend>
      {[
        ['ONLINE', 'Online'],
        ['OFFLINE', 'Offline'],
      ].map(([v, l]) => (
        <label key={v} className="flex min-h-12 cursor-pointer items-center gap-2 rounded-md border-[1.5px] border-line-brand px-4 font-extrabold has-[:checked]:border-brand has-[:checked]:bg-brand-soft">
          <input type="radio" value={v} className="accent-brand" {...reg} />
          {l}
        </label>
      ))}
    </fieldset>
  )
}

export const Rows = ({ children }: { children: ReactNode }) => <ul className="flex flex-col divide-y divide-line-brand">{children}</ul>
export const Row = ({ children }: { children: ReactNode }) => (
  <li className="flex flex-col gap-2 py-3 md:flex-row md:items-center md:justify-between md:gap-4">{children}</li>
)
export const Empty = ({ text }: { text: string }) => <p className="font-semibold text-ink-secondary">{text}</p>
export const BackLink = ({ to, children }: { to: string; children: ReactNode }) => (
  <Link to={to} className="inline-flex min-h-11 items-center self-start font-extrabold text-brand-strong underline">
    {children}
  </Link>
)
export const linkBtn = 'inline-flex min-h-11 items-center font-extrabold text-brand-strong underline'

// Lỗi nghiệp vụ 409 (lớp đầy, chưa mua, đã có lớp...) hiện lý do của máy chủ trong khung riêng; lỗi khác để WriteError.
export const isRejected = (e: unknown) => e instanceof ApiError && e.status === 409
