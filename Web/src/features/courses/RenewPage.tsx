import { useRef, useState } from 'react'
import { ApiError } from '../../lib/api'
import { Link, useNavigate, useParams } from 'react-router'
import { LoadError, LoadingState, StateCard } from '../../components/states'
import { isApiError, useCreateOrder } from '../checkout/api'
import { BonusConfirm, BonusPicker, useBonusChoice } from '../checkout/bonus'
import { formatDays, formatVnd } from '../checkout/format'
import { useMyCourses } from '../home/api'
import { useCatalogDetail } from '../lectures/api'
import { pillPrimary } from '../practice/questions/ui'
import { formatDate } from './access'
import { newExpiry } from './renewDate'

// FR-COM-06, D-33: chọn gói gia hạn, thấy trước "Ngày hết hạn mới", rồi vào đơn hàng/VietQR đã có.
const Notice = ({ title, to, link }: { title: string; to: string; link: string }) => (
  <div className="flex flex-col gap-4 lg:gap-6">
    <h1 className="text-2xl font-black text-ink lg:text-4xl">Gia hạn khóa học</h1>
    <StateCard title={title} actions={<Link to={to} className="inline-flex min-h-12 items-center font-black text-brand-strong">{link}</Link>} />
  </div>
)

export function RenewPage() {
  const slug = useParams().slug
  const detail = useCatalogDetail(slug, true)
  const mine = useMyCourses(true)
  const create = useCreateOrder()
  const navigate = useNavigate()
  const [picked, setPicked] = useState<number | null>(null)
  const key = useRef<{ id: string; key: string } | null>(null)
  const [confirming, setConfirming] = useState(false)
  const sorted = [...(detail.data?.products ?? [])].sort((a, b) => a.accessDays - b.accessDays)
  const product = sorted.find((p) => p.id === picked) ?? sorted[0]
  const bonus = useBonusChoice(product?.id)
  if (detail.isPending || mine.isPending) return <LoadingState />
  if (detail.error instanceof ApiError && detail.error.status === 404) return <Notice title="Không tìm thấy khóa học" to="/khoa-hoc" link="Xem khóa học" />
  if (detail.isError) return <LoadError error={detail.error} onRetry={() => void detail.refetch()} />
  if (mine.isError) return <LoadError error={mine.error} onRetry={() => void mine.refetch()} />
  const course = detail.data
  const entry = mine.data.find((c) => c.slug === course.slug && c.status !== 'TRIAL')
  if (!entry || !product) return <Notice title="Chưa gia hạn được khóa này" to={`/khoa-hoc/${course.slug}`} link="Về trang khóa học" />
  // Khóa không giới hạn thời gian (expiresAt null) không có gì để gia hạn.
  if (entry.status === 'ACTIVE' && entry.expiresAt == null && !entry.bonus)
    return (
      <div className="flex flex-col gap-4 lg:gap-6">
        <h1 className="text-2xl font-black text-ink lg:text-4xl">Gia hạn khóa học</h1>
        <section role="status" className="flex flex-col items-start gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
          <p className="font-bold text-ink">Khóa của bạn không giới hạn thời gian, không cần gia hạn.</p>
          <Link to={`/khoa-hoc/${course.slug}`} className={pillPrimary}>Về khóa học</Link>
        </section>
      </div>
    )
  const products = sorted
  const order = `${product.id}:${bonus.picked.join(',')}`
  const paymentUnavailable = key.current?.id === order && isApiError(create.error, 503, 'payment_unavailable')
  const submit = () => {
    if (key.current?.id !== order) key.current = { id: order, key: crypto.randomUUID() }
    setConfirming(false)
    create.mutate({ productIds: [product.id], bonusChoices: bonus.body, key: key.current.key }, { onSuccess: (o) => navigate(`/don-hang/${o.code}`) })
  }
  return (
    <div className="flex flex-col gap-4 lg:gap-6">
      <h1 className="text-2xl font-black text-ink lg:text-4xl">Gia hạn khóa học</h1>
      <section aria-label="Gia hạn" className="flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
        <h2 className="text-xl font-black text-ink">{course.title}</h2>
        <dl className="flex flex-col gap-2">
          <div><dt className="text-[13px] font-extrabold text-ink-secondary">Ngày hết hạn hiện tại</dt><dd className="font-extrabold text-ink">{entry.expiresAt ? formatDate(entry.expiresAt) : '—'}</dd></div>
          <div><dt className="text-[13px] font-extrabold text-ink-secondary">Ngày hết hạn mới</dt><dd className="font-extrabold text-brand-strong">{formatDate(newExpiry(entry.expiresAt, product.accessDays).toISOString())}</dd></div>
        </dl>
        <fieldset className="flex flex-col gap-2">
          <legend className="sr-only">Chọn gói gia hạn</legend>
          {products.map((p) => (
            <label key={p.id} className={`flex min-h-12 cursor-pointer items-center gap-3 rounded-sm border px-3 py-2 ${p.id === product.id ? 'border-brand bg-subtle' : 'border-line'}`}>
              <input type="radio" name="product" checked={p.id === product.id} onChange={() => setPicked(p.id)} className="size-4 accent-brand" />
              <span className="flex-1 font-extrabold text-ink">{formatDays(p.accessDays)}</span>
              <span className="font-extrabold text-brand-strong">{formatVnd(p.priceVnd)}</span>
            </label>
          ))}
        </fieldset>
        <BonusPicker bonus={bonus} />
        {confirming && bonus.missing > 0 && <BonusConfirm bonus={bonus} onPay={submit} onBack={() => setConfirming(false)} />}
        {create.isError && <p role="alert" className="font-bold text-danger">Không tạo được đơn. Vui lòng thử lại.</p>}
        <button type="button" disabled={create.isPending || !bonus.ready} onClick={() => (bonus.missing > 0 ? setConfirming(true) : submit())} className={pillPrimary}>
          {create.isPending ? 'Đang tạo đơn...' : paymentUnavailable ? 'Thử lại' : 'Tiếp tục thanh toán'}
        </button>
      </section>
    </div>
  )
}
