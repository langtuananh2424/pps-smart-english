import { useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import cam from '../../assets/checkout/cam-nhay-mung.png'
import { NETWORK_ERROR } from '../../auth/formErrors'
import { ResendVerification } from '../../auth/ResendVerification'
import { ApiError } from '../../lib/api'
import { useMe } from '../profile/api'
import { isApiError, useCreateOrder, type OrderView } from './api'
import { titles, useOffer } from './bonus'
import { formatVnd } from './format'
import { btnOutline, btnPrimary, card, Field, PageHead, StatusBadge } from './ui'

// Quyền học đã mở (FR-COM-03).
export function PaidView({ order }: { order: OrderView }) {
  const course = order.items.find((i) => i.course)?.course
  const me = useMe()
  return (
    <div className="flex flex-col gap-4 lg:gap-6">
      <PageHead title="Thanh toán thành công" sub={order.code} />
      <section aria-label="Kết quả thanh toán" className="flex items-center gap-3 rounded-[18px] border border-line bg-success-bg p-5">
        <div className="flex min-w-0 flex-1 flex-col gap-1.5 break-words">
          <h2 className="text-[22px] font-black leading-[30px] text-success-fg">Khóa học đã được mở</h2>
          <p className="text-[15px] font-semibold text-ink">
            {course ? `Bạn có thể bắt đầu học ${course.title}.` : 'Quyền lợi đã được cộng vào tài khoản.'}
          </p>
        </div>
        <img src={cam} alt="" className="size-[72px] shrink-0 object-contain lg:size-[92px]" />
      </section>
      <section aria-label="Thông tin đơn" className={card}>
        <StatusBadge status="PAID" />
        <dl className="flex flex-col gap-3">
          <Field label="Gói đã mua">{order.items.map((i) => i.name).join(', ')}</Field>
          <Field label="Tổng thanh toán">{formatVnd(order.totalVnd)}</Field>
          <Field label="Phương thức">Chuyển khoản QR</Field>
          <Field label="Quyền học">Đã mở khóa</Field>
          <BonusField order={order} />
        </dl>
        <div className="flex flex-wrap gap-2">
          {course && <Link to={`/bai-giang/khoa/${course.id}`} className={btnPrimary}>Vào bài giảng</Link>}
          <Link to="/don-hang" className={btnOutline}>Về đơn hàng</Link>
        </div>
        {me.data?.emailVerified === false && (
          <div className="flex flex-wrap items-center gap-x-3 gap-y-1 rounded-sm bg-brand-soft p-3 text-sm font-bold text-brand-ink">
            <span className="flex-1">Xác minh email để nhận hóa đơn và lấy lại mật khẩu khi cần.</span>
            <ResendVerification className="min-h-10 font-extrabold text-brand-strong underline" />
          </div>
        )}
      </section>
    </div>
  )
}

export function BonusField({ order }: { order: OrderView }) {
  const bonus = order.items.flatMap((i) => i.bonusCourses ?? [])
  return bonus.length ? <Field label="Khóa mở kèm">{titles(bonus)}</Field> : null
}

// Hết hạn: tạo đơn mới cùng gói (đơn cũ không dùng lại được). Một key cho cả lần xác nhận, bấm lại sau lỗi mạng giữ nguyên.
export function ExpiredView({ order }: { order: OrderView }) {
  const navigate = useNavigate()
  const create = useCreateOrder()
  const key = useRef(crypto.randomUUID())
  // Đơn mới giữ khóa tặng đã chọn: phần trùng với danh sách chọn hiện tại của gói (đơn web chỉ có một gói).
  const item = order.items[0]
  const offer = useOffer(item?.bonusCourses?.length ? item.productId : undefined)
  const chosen = item?.bonusCourses?.filter((c) => offer.data?.choices?.some((o) => o.id === c.id)).map((c) => c.id) ?? []
  const waiting = !!item?.bonusCourses?.length && !offer.isSuccess
  const [error, setError] = useState<unknown>(null)
  const retry = () => {
    setError(null)
    create.mutate(
      { productIds: order.items.map((i) => i.productId), bonusChoices: chosen.length ? { [item.productId]: chosen } : undefined, key: key.current },
      { onSuccess: (o) => navigate(`/don-hang/${o.code}`), onError: setError },
    )
  }
  return (
    <div className="flex flex-col gap-4 lg:gap-6">
      <PageHead title="Mã thanh toán đã hết hạn" />
      <section className={card}>
        <StatusBadge status="EXPIRED" />
        <p className="text-[17px] font-extrabold text-ink">Tạo đơn mới để nhận mã thanh toán mới.</p>
        <p className="text-[15px] font-semibold text-ink-secondary">Đơn chưa được xác nhận thanh toán.</p>
        {error != null && <p role="alert" className="text-sm font-bold text-danger">{error instanceof ApiError ? error.message : NETWORK_ERROR}</p>}
        <div className="flex flex-wrap gap-2">
          <button type="button" onClick={retry} disabled={create.isPending || waiting} className={btnPrimary}>
            {create.isPending ? 'Đang tạo đơn...' : isApiError(error, 503, 'payment_unavailable') ? 'Thử lại' : 'Tạo đơn mới'}
          </button>
          <Link to="/don-hang" className={btnOutline}>Về đơn hàng</Link>
        </div>
        {waiting && offer.isError && (
          <p role="alert" className="text-sm font-bold text-danger">
            Không tải được khóa mở kèm.{' '}
            <button type="button" onClick={() => void offer.refetch()} className="underline">
              Tải lại
            </button>
          </p>
        )}
        <dl><Field label="Mã đơn">{order.code}</Field></dl>
      </section>
    </div>
  )
}
