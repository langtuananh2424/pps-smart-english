import type { ReactNode } from 'react'
import camChao from '../assets/cam-chao.png'
import camHeDau from '../assets/home/cam-he-dau.png'
import camKinh from '../assets/home/cam-kinh.png'
import camMung from '../assets/checkout/cam-nhay-mung.png'
import { ApiError } from '../lib/api'

// Trạng thái dùng chung (Figma 479:11217): thẻ giữa trang có Cam, nhãn, tiêu đề, mô tả, nút.
export type StateTone = 'info' | 'warn' | 'danger' | 'success'
const TONE: Record<StateTone, { badge: string; disc: string }> = {
  info: { badge: 'bg-brand-soft text-brand-ink', disc: 'bg-brand-soft' },
  warn: { badge: 'bg-reward-bg text-reward-fg', disc: 'bg-reward-bg' },
  danger: { badge: 'bg-danger-bg text-danger-fg', disc: 'bg-danger-bg' },
  success: { badge: 'bg-success-bg text-success-fg', disc: 'bg-success-bg' },
}
const CAM = { chao: camChao, doc: camKinh, heDau: camHeDau, mung: camMung }

export const stateBtn = 'inline-flex min-h-12 items-center justify-center rounded-full px-6 text-base font-black'
export const stateBtnPrimary = `${stateBtn} bg-brand-strong text-white shadow-edge-primary`
export const stateBtnSecondary = `${stateBtn} border-[1.5px] border-line-input bg-surface text-ink shadow-edge-neutral`

export interface StateCardProps {
  tone?: StateTone
  cam?: keyof typeof CAM
  badge?: string
  title: string
  hint?: ReactNode
  actions?: ReactNode
  /** alert cho lỗi, status cho còn lại */
  role?: 'alert' | 'status'
}

export function StateCard({ tone = 'info', cam = 'doc', badge, title, hint, actions, role = 'status' }: StateCardProps) {
  const t = TONE[tone]
  return (
    <section role={role} className="mx-auto my-8 flex w-full max-w-[350px] flex-col items-center rounded-lg border border-line-brand bg-subtle/60 px-6 py-6 text-center shadow-edge-card">
      <div className={`grid size-24 place-items-center rounded-full ${t.disc}`}>
        <img src={CAM[cam]} alt="" className="size-20 object-contain" />
      </div>
      {badge && <span className={`mt-3 rounded-full px-3 py-1 text-xs font-extrabold ${t.badge}`}>{badge}</span>}
      <h2 className="mt-3 text-2xl font-black text-ink">{title}</h2>
      {hint && <div className="mt-2 text-sm font-semibold text-ink-secondary">{hint}</div>}
      {actions && <div className="mt-4 flex flex-wrap justify-center gap-3">{actions}</div>}
    </section>
  )
}

export function LoadingState({ label = 'Đang tải dữ liệu...' }: { label?: string }) {
  return (
    <div role="status" aria-busy="true" className="rounded-lg border border-line-brand bg-surface p-5">
      <p className="text-sm font-semibold text-ink-secondary">{label}</p>
      {['w-full', 'w-2/3', 'w-5/6'].map((w) => (
        <div key={w} aria-hidden="true" className={`mt-3 h-5 animate-pulse rounded-full bg-muted motion-reduce:animate-none ${w}`} />
      ))}
    </div>
  )
}

export const EmptyState = ({ title = 'Chưa có dữ liệu', hint = 'Khi có nội dung mới, bạn sẽ thấy ở đây.' }: { title?: string; hint?: ReactNode }) => (
  <StateCard badge="Chưa có gì để hiển thị" title={title} hint={hint} />
)

const RetryButton = ({ onRetry }: { onRetry: () => void }) => (
  <button type="button" onClick={() => onRetry()} className={stateBtnPrimary}>
    Thử lại
  </button>
)

export const ErrorState = ({ onRetry, title = 'Chưa tải được thông tin', hint = 'Kiểm tra kết nối rồi thử lại.' }: { onRetry: () => void; title?: string; hint?: ReactNode }) => (
  <StateCard role="alert" tone="danger" cam="heDau" badge="Không thể tải dữ liệu" title={title} hint={hint} actions={<RetryButton onRetry={onRetry} />} />
)

export const OfflineState = ({ onRetry }: { onRetry: () => void }) => (
  <StateCard role="alert" tone="warn" cam="heDau" badge="Chưa có kết nối mạng" title="Bạn đang mất kết nối" hint="Kết nối lại để làm mới màn hình." actions={<RetryButton onRetry={onRetry} />} />
)

// Lỗi không phải ApiError (fetch văng) hoặc trình duyệt báo offline: coi là mất mạng.
export const isOfflineError = (e: unknown) => !(e instanceof ApiError) || (typeof navigator !== 'undefined' && navigator.onLine === false)

/** Một chỗ chọn giữa "Tải lỗi" và "Mất mạng" cho query lỗi. */
export const LoadError = ({ error, onRetry, ...rest }: { error: unknown; onRetry: () => void; title?: string; hint?: ReactNode }) =>
  isOfflineError(error) ? <OfflineState onRetry={onRetry} /> : <ErrorState onRetry={onRetry} {...rest} />
