// Trạng thái: chấm 8px + chữ. <Status tone="success">Xuất bản</Status>
// success: Xuất bản, Đã thanh toán · neutral: Nháp, Hết hạn · warning: Chờ… · danger: Lỗi, Khóa · brand
import type { ReactNode } from 'react'

export type StatusTone = 'success' | 'neutral' | 'warning' | 'danger' | 'brand'

const DOT: Record<StatusTone, string> = {
  success: 'bg-success',
  neutral: 'bg-ink-muted',
  warning: 'bg-reward-star',
  danger: 'bg-danger',
  brand: 'bg-brand',
}

export function Status({ tone = 'neutral', children }: { tone?: StatusTone; children: ReactNode }) {
  return (
    <span className="inline-flex items-center gap-2 text-[13px] text-ink">
      <span aria-hidden="true" className={`size-2 shrink-0 rounded-full ${DOT[tone]}`} />
      {children}
    </span>
  )
}
