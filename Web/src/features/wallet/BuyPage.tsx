import { useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { EmptyState, LoadError, LoadingState } from '../../components/states'
import { formatVnd } from '../checkout/format'
import { isApiError, useCreateOrder } from '../checkout/api'
import { pillPrimary } from '../practice/questions/ui'
import { useAddons } from './api'

// FR-COM-05: chọn gói nạp lượt rồi vào luồng đơn hàng/VietQR đã có (/don-hang/:code).
export function BuyPage() {
  const addons = useAddons()
  const create = useCreateOrder()
  const navigate = useNavigate()
  const [picked, setPicked] = useState<number | null>(null)
  const key = useRef<{ id: number; key: string } | null>(null) // một Idempotency-Key cho mỗi gói
  if (addons.isPending) return <LoadingState />
  if (addons.isError) return <LoadError error={addons.error} onRetry={() => void addons.refetch()} />
  if (addons.data.length === 0) return <EmptyState title="Chưa có gói lượt để mua" hint="Vui lòng quay lại sau." />
  const sel = addons.data.find((p) => p.id === picked)
  const paymentUnavailable = key.current?.id === sel?.id && isApiError(create.error, 503, 'payment_unavailable')
  const submit = () => {
    if (!sel) return
    if (key.current?.id !== sel.id) key.current = { id: sel.id, key: crypto.randomUUID() }
    create.mutate({ productIds: [sel.id], key: key.current.key }, { onSuccess: (o) => navigate(`/don-hang/${o.code}`) })
  }
  return (
    <div className="flex flex-col gap-4 lg:gap-6">
      <h1 className="text-2xl font-black text-ink lg:text-4xl">Mua thêm lượt chấm</h1>
      <p className="font-semibold text-ink-secondary">Lượt mua thêm không reset theo tuần.</p>
      <fieldset className="grid grid-cols-2 gap-3 lg:grid-cols-3">
        <legend className="sr-only">Chọn gói lượt</legend>
        {addons.data.map((p) => (
          <label key={p.id} className={`flex min-h-24 cursor-pointer flex-col items-center justify-center gap-1 rounded-lg border-[1.5px] p-3 focus-within:ring-2 focus-within:ring-brand ${p.id === picked ? 'border-brand bg-subtle' : 'border-line bg-surface'}`}>
            <input type="radio" name="addon" className="sr-only" checked={p.id === picked} onChange={() => setPicked(p.id)} />
            <span className="text-3xl font-black text-ink">{p.aiQuota}</span>
            <span className="text-sm font-bold text-ink-secondary">lượt</span>
            <span className="font-extrabold text-brand-strong">{formatVnd(p.priceVnd)}</span>
          </label>
        ))}
      </fieldset>
      {create.isError && <p role="alert" className="font-bold text-danger">Không tạo được đơn. Vui lòng thử lại.</p>}
      <div className="flex flex-wrap gap-3">
        <button type="button" disabled={!sel || create.isPending} onClick={submit} className={pillPrimary}>
          {create.isPending ? 'Đang tạo đơn...' : paymentUnavailable ? 'Thử lại' : 'Tiếp tục thanh toán'}
        </button>
        <Link to="/vi-luot" className="inline-flex min-h-12 items-center px-4 font-black text-ink">Quay lại</Link>
      </div>
    </div>
  )
}
