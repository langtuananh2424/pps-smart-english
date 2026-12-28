import type { ReactNode } from 'react'
import type { FieldError, UseFormRegisterReturn } from 'react-hook-form'
import { Link } from 'react-router'
import { Button, Field as KitField, Select, labelClass } from '../../components/staff'
import { ApiError } from '../../lib/api'
import { MODE_LABEL } from '../teaching/format'
import type { ClassRow, WeeklySlot } from './api'

export const GV = '/giao-vu'
export const classPath = (id: number, sub = '') => `${GV}/lop/${id}${sub}`
export const isFull = (c: Pick<ClassRow, 'activeMembers' | 'capacity'>) => c.activeMembers >= c.capacity
export const fmtDate = (v: string | null | undefined) => (v ? new Date(v).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' }) : '—')
const DAY = (d: number) => (d === 7 ? 'CN' : `T${d + 1}`)
// Lịch tuần gọn: một khung giờ "T5, T7 · 19:00–20:30"; nhiều khung giờ khác nhau "T3 18:00–19:30 · T6 19:00–20:30".
export function fmtSlots(slots: WeeklySlot[] | undefined): string {
  if (!slots?.length) return 'Chưa có lịch'
  const groups = new Map<string, number[]>()
  for (const s of slots) groups.set(`${s.start}–${s.end}`, [...(groups.get(`${s.start}–${s.end}`) ?? []), s.dayOfWeek])
  const parts = [...groups].map(([time, days]) => [days.map(DAY).join(', '), time])
  return parts.length === 1 ? parts[0].join(' · ') : parts.map((p) => p.join(' ')).join(' · ')
}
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

export const fieldLabel = labelClass

// Ô nhập hoặc ô chọn kèm nhãn và lỗi theo field, dựng từ ô của bộ kit (cao 36px).
export function Field({ id, label, reg, error, type = 'text', placeholder, children }: FieldProps) {
  const common = { id, 'aria-invalid': !!error, 'aria-describedby': error ? `${id}-err` : undefined, ...reg }
  return (
    <div className="flex min-w-0 flex-col gap-1.5">
      <label htmlFor={id} className={fieldLabel}>
        {label}
      </label>
      {children ? <Select {...common}>{children}</Select> : <KitField type={type} placeholder={placeholder} {...common} />}
      {error && (
        <p id={`${id}-err`} role="alert" className="text-xs font-bold text-danger-fg">
          {error.message}
        </p>
      )}
    </div>
  )
}

// Hai thẻ chọn hình thức học.
export function ModePick({ reg }: { reg: UseFormRegisterReturn }) {
  return (
    <fieldset className="grid gap-2 sm:grid-cols-2">
      <legend className={`mb-1.5 ${fieldLabel}`}>Hình thức</legend>
      {Object.entries(MODE_LABEL).map(([v, l]) => (
        <label key={v} className="flex min-h-11 cursor-pointer items-center gap-2 rounded-[8px] border border-line-input px-3 text-[13px] font-bold has-[:checked]:border-brand has-[:checked]:bg-subtle md:min-h-9">
          <input type="radio" value={v} className="accent-brand" {...reg} />
          {l}
        </label>
      ))}
    </fieldset>
  )
}

export const Rows = ({ children }: { children: ReactNode }) => <ul className="flex flex-col divide-y divide-line">{children}</ul>
export const Row = ({ children }: { children: ReactNode }) => (
  <li className="flex flex-col gap-2 py-2.5 text-[13px] md:flex-row md:items-center md:justify-between md:gap-4">{children}</li>
)
export const Empty = ({ text }: { text: string }) => <p className="py-2 text-[13px] text-ink-secondary">{text}</p>
export const BackLink = ({ to, children }: { to: string; children: ReactNode }) => (
  <Link to={to} className="inline-flex min-h-11 items-center self-start text-[13px] font-bold text-brand-strong hover:underline md:min-h-9">
    {children}
  </Link>
)
export const linkBtn = 'inline-flex min-h-11 items-center text-[13px] font-bold text-brand-strong hover:underline md:min-h-9'

// Lỗi chung của form (lỗi theo ô nằm dưới từng ô).
export const FormError = ({ children }: { children: ReactNode }) => (
  <p role="alert" className="text-[13px] font-bold text-danger-fg">
    {children}
  </p>
)

// Lỗi nghiệp vụ 409 (lớp đầy, chưa mua, đã có lớp...) hiện lý do của máy chủ trong khung riêng; lỗi khác để WriteError.
export const isRejected = (e: unknown) => e instanceof ApiError && e.status === 409
