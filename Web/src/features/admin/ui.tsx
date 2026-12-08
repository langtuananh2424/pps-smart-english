import type { ReactNode } from 'react'
import type { FieldError, UseFormRegisterReturn } from 'react-hook-form'
import { z } from 'zod'
import cam from '../../assets/cam-chao.png'
import { NETWORK_ERROR } from '../../auth/formErrors'
import { ApiError } from '../../lib/api'
import type { OrderStatus } from '../checkout/api'
import { STATUS_BADGE } from '../checkout/format'
import { btnOutline, btnPrimary } from '../checkout/ui'
import { Button, Field, labelClass, Status, type StatusTone } from '../../components/staff'
import { fmtTime as fmtDateTime } from '../teaching/format'

export { btnOutline, btnPrimary }

export const reasonSchema = z.object({ reason: z.string().trim().min(1, 'Vui lòng nhập lý do thay đổi').max(500, 'Lý do tối đa 500 ký tự') })

export function Section({ title, children, tone = 'plain' }: { title: string; children: ReactNode; tone?: 'plain' | 'brand' }) {
  return (
    <section
      className={`flex flex-col gap-2.5 rounded-lg border border-line-brand p-5 shadow-edge-card ${tone === 'brand' ? 'bg-subtle' : 'bg-surface'}`}
    >
      <h2 className={`text-lg font-black leading-6 ${tone === 'brand' ? 'text-brand-strong' : 'text-ink'}`}>{title}</h2>
      {children}
    </section>
  )
}

export function Loading({ text = 'Đang tải...' }: { text?: string }) {
  return (
    <p role="status" className="font-bold text-ink-secondary">
      {text}
    </p>
  )
}

// Lỗi tải: 403 báo không có quyền, 4xx khác hiện thông điệp máy chủ (thử lại vô ích); lỗi mạng/5xx mới có nút Thử lại.
export function RetryError({ onRetry, error, title }: { onRetry: () => void; error?: unknown; title?: string }) {
  if (error instanceof ApiError && error.status < 500) {
    return (
      <p role="alert" className="font-bold text-ink-secondary">
        {error.status === 403 ? 'Bạn không có quyền xem nội dung này.' : error.message}
      </p>
    )
  }
  return (
    <p role="alert" className="font-bold text-ink-secondary">
      {title && <strong>{title}. </strong>}
      {NETWORK_ERROR}{' '}
      <button type="button" onClick={onRetry} className="min-h-11 font-extrabold text-brand-strong underline">
        Thử lại
      </button>
    </p>
  )
}

export const isLastAdmin = (e: unknown) => e instanceof ApiError && e.status === 409 && e.code === 'last_admin'

// Lỗi lệnh ghi: 403 không có quyền, lỗi mạng kèm thử lại, còn lại hiện thông điệp của máy chủ (400, 409 role_taken...).
// Lỗi 400 kèm details hiện thêm lý do từng trường; form đã gắn lỗi vào ô thì truyền hideDetails để khỏi lặp.
export function WriteError({ error, onRetry, hideDetails }: { error: unknown; onRetry?: () => void; hideDetails?: boolean }) {
  if (!(error instanceof ApiError)) return <RetryError onRetry={onRetry ?? (() => {})} />
  if (error.status === 403) {
    return (
      <p role="alert" className="font-bold text-danger-fg">
        Bạn không có quyền thực hiện thao tác này.
      </p>
    )
  }
  // 400 kèm details {trường: lý do}: chỉ hiện lý do (không hiện tên trường kỹ thuật), bỏ trùng thông điệp chính.
  const d = error.details
  const reasons = !hideDetails && d && typeof d === 'object' ? [...new Set(Object.values(d).filter((v): v is string => typeof v === 'string' && v !== error.message))] : []
  return (
    <div role="alert" className="font-bold text-danger-fg">
      <p>{error.message}</p>
      {reasons.length > 0 && (
        <ul className="list-disc pl-5 text-sm font-semibold">
          {reasons.map((r) => (
            <li key={r}>{r}</li>
          ))}
        </ul>
      )}
    </div>
  )
}

interface FieldTextProps {
  id: string
  label: string
  reg: UseFormRegisterReturn
  error?: FieldError
  placeholder?: string
  hint?: string
}

export function FieldText({ id, label, reg, error, placeholder, hint }: FieldTextProps) {
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className={staffLabel}>
        {label}
      </label>
      <Field id={id} placeholder={placeholder} aria-invalid={!!error} aria-describedby={error ? `${id}-err` : undefined} {...reg} />
      {hint && !error && <p className="text-xs text-ink-secondary">{hint}</p>}
      {error && (
        <p id={`${id}-err`} role="alert" className="text-xs font-bold text-danger-fg">
          {error.message}
        </p>
      )}
    </div>
  )
}

// Khối "Nhật ký" của mọi form ghi RBAC: lý do bắt buộc (Figma 482:15786).
export const ReasonSection = ({ reg, error }: { reg: UseFormRegisterReturn; error?: FieldError }) => (
  <>
    <Section title="Nhật ký">
      <FieldText id="reason" label="Lý do · Bắt buộc" reg={reg} error={error} placeholder="Nhập lý do thay đổi" />
    </Section>
    <p className="font-semibold text-ink-secondary">Sẽ ghi nhật ký.</p>
  </>
)

export const LoadMore = ({ onClick, busy }: { onClick: () => void; busy: boolean }) => (
  <Button onClick={onClick} disabled={busy} className="self-start">
    {busy ? 'Đang tải...' : 'Tải thêm'}
  </Button>
)

// dd/mm/yyyy HH:mm; rỗng thì gạch ngang.
export const fmtTime = (iso: string | null) => (iso ? fmtDateTime(iso) : '—')

const ORDER_TONE: Record<OrderStatus, StatusTone> = { PAID: 'success', PENDING: 'warning', EXPIRED: 'neutral', CANCELLED: 'neutral' }
export const OrderStatusDot = ({ status }: { status: OrderStatus }) => <Status tone={ORDER_TONE[status]}>{STATUS_BADGE[status].label}</Status>

export const staffLabel = labelClass

// Figma 482:16225: thao tác bị chặn vì sẽ gỡ quyền quản trị cuối cùng.
export function LastAdminBlock({ onBack }: { onBack: () => void }) {
  return (
    <section role="alert" className="mx-auto mt-6 flex w-full max-w-[400px] flex-col items-center gap-3 rounded-lg border border-line-brand bg-page p-6 text-center shadow-edge-card">
      <img src={cam} alt="" className="size-28 rounded-full bg-danger-bg object-contain" />
      <Status tone="danger">Cập nhật bị chặn</Status>
      <p className="text-sm font-semibold text-ink-secondary">Quản trị</p>
      <h2 className="text-lg font-bold text-ink">Không thể gỡ quyền quản trị cuối cùng</h2>
      <p className="font-semibold text-ink-secondary">Cần giữ ít nhất một người có quyền quản trị.</p>
      <p className="font-semibold text-ink-secondary">Gán quyền quản trị cho một nhân sự khác trước khi tiếp tục.</p>
      <button type="button" onClick={onBack} className={btnPrimary}>
        Quay lại phân quyền
      </button>
    </section>
  )
}

// Hàng bảng: cột đều nhau trên desktop, xếp dọc trên mobile.
export const rowCls = 'grid gap-1 border-b border-line-brand p-2.5 last:border-b-0 md:grid-cols-3 md:items-center md:gap-4'
export const headCls = 'hidden gap-4 rounded-sm bg-muted p-2.5 text-[15px] font-extrabold text-ink-secondary md:grid md:grid-cols-3'
