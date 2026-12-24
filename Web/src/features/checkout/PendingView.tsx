import { useEffect, useState } from 'react'
import QRCode from 'qrcode'
import { Link } from 'react-router'
import { ApiError } from '../../lib/api'
import { useSimulatePay, type OrderView } from './api'
import { BonusField } from './OrderResults'
import { formatCountdown, formatVnd } from './format'
import { btnOutline, card, Field, PageHead, Pill } from './ui'

function useCountdown(expiresAt: string) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const t = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(t)
  }, [])
  return new Date(expiresAt).getTime() - now
}

// QR vẽ ở client từ chuỗi backend trả về (D-78).
function Qr({ content }: { content: string }) {
  const [src, setSrc] = useState('')
  const [failed, setFailed] = useState(false)
  useEffect(() => {
    let live = true
    setFailed(false)
    QRCode.toDataURL(content, { margin: 1, width: 360 }).then(
      (u) => live && setSrc(u),
      () => live && (setSrc(''), setFailed(true)),
    )
    return () => {
      live = false
    }
  }, [content])
  if (failed) {
    return (
      <p role="alert" className="grid size-[184px] place-items-center rounded-md border border-line bg-subtle p-4 text-center text-xs font-bold text-ink-secondary">
        Không tạo được mã QR. Vui lòng chuyển khoản theo thông tin bên cạnh.
      </p>
    )
  }
  return src ? (
    <img src={src} alt="Mã QR thanh toán" className="size-[184px] rounded-md border border-line bg-white" />
  ) : (
    <div aria-hidden="true" className="size-[184px] animate-pulse rounded-md bg-muted" />
  )
}

function CopyField({ label, display, copyValue }: { label: string; display?: string; copyValue?: string }) {
  const [copied, setCopied] = useState(false)
  useEffect(() => {
    if (!copied) return
    const t = setTimeout(() => setCopied(false), 1800)
    return () => clearTimeout(t)
  }, [copied])
  const copy = async () => {
    if (!copyValue) return
    try {
      await navigator.clipboard?.writeText(copyValue)
      setCopied(true)
    } catch {
      // Trình duyệt chặn clipboard trên ngữ cảnh không an toàn: bỏ qua im lặng.
    }
  }
  return (
    <div className="flex items-end justify-between gap-3">
      <Field label={label}>{display ?? '—'}</Field>
      {copyValue && (
        <button
          type="button"
          onClick={() => void copy()}
          aria-label={`Sao chép ${label.toLowerCase()}`}
          className="min-h-9 shrink-0 rounded-sm border border-line bg-subtle px-3 text-xs font-extrabold text-brand-strong transition-colors hover:border-line-brand"
        >
          {copied ? 'Đã chép' : 'Sao chép'}
        </button>
      )}
    </div>
  )
}

export function PendingView({ order }: { order: OrderView }) {
  const left = useCountdown(order.expiresAt)
  const pay = useSimulatePay(order.code)
  const payment = order.payment
  if (!payment && left > 0) return <PageHead title="Đang tạo mã thanh toán" />
  return (
    <div className="flex flex-col gap-4 lg:gap-6">
      <PageHead title="Thanh toán đơn hàng" sub="Quét mã bằng ứng dụng ngân hàng để thanh toán." />
      <div className="grid gap-4 lg:grid-cols-2">
        <section aria-label="Mã QR" className={`${card} items-center`}>
          <Pill className="bg-reward-bg text-ink">Đang chờ thanh toán</Pill>
          {payment && left > 0 && <Qr content={payment.qrContent} />}
          <p role="timer" className="self-start text-sm font-semibold text-ink-secondary">
            {left > 0 ? (
              <>Mã hết hạn sau <b className="font-extrabold text-ink">{formatCountdown(left)}</b></>
            ) : (
              'Mã đã hết hạn, đang cập nhật...'
            )}
          </p>
        </section>
        <div className="flex flex-col gap-3">
          <section aria-label="Thông tin chuyển khoản" className={card}>
            <dl className="flex flex-col gap-3">
              <CopyField label="Số tiền" display={formatVnd(order.totalVnd)} copyValue={String(order.totalVnd)} />
              <CopyField label="Nội dung chuyển khoản" display={order.transferContent} copyValue={order.transferContent} />
              <CopyField label="Mã đơn" display={order.code} copyValue={order.code} />
              <BonusField order={order} />
            </dl>
            <p className="text-[15px] font-semibold text-ink-secondary">
              Giữ nguyên số tiền và nội dung. Quyền học sẽ mở sau khi giao dịch được xác nhận.
            </p>
            <Link to="/don-hang" className={btnOutline}>Xem đơn hàng</Link>
          </section>
          {payment?.simulatable && (
            <section aria-label="Giả lập thanh toán" className="flex flex-col gap-3 rounded-md border border-line bg-ai-bg p-3.5">
              <p className="text-sm font-extrabold text-ai-edge">Môi trường thử: giả lập thanh toán</p>
              <button type="button" onClick={() => pay.mutate()} disabled={pay.isPending} className={`${btnOutline} self-start`}>
                {pay.isPending ? 'Đang xử lý...' : 'Giả lập đã thanh toán'}
              </button>
              {pay.isError && (
                <p role="alert" className="text-sm font-bold text-danger">
                  {pay.error instanceof ApiError ? pay.error.message : 'Không giả lập được.'}
                </p>
              )}
            </section>
          )}
        </div>
      </div>
    </div>
  )
}
