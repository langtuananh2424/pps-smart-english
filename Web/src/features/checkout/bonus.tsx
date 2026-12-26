import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { api } from '../../lib/api'
import { useMyCourses } from '../home/api'

// FR-COM-08: khóa mở kèm của một gói, lấy từ GET /api/products.
export interface CourseRef {
  id: number
  slug: string
  title: string
}
export interface Offer {
  id: number
  included?: CourseRef[]
  choices?: CourseRef[]
  choiceMax?: number
}

export const useOffer = (productId: number | undefined) =>
  useQuery({
    queryKey: ['products'],
    queryFn: () => api<Offer[]>('/products'),
    select: (all) => all.find((o) => o.id === productId) ?? null,
    enabled: productId != null,
  })

export const titles = (list: CourseRef[]) => list.map((c) => c.title).join(', ')

/** Chọn khóa tặng cho một gói. ready = đã biết gói có khóa tặng hay không (chưa biết thì không được tạo đơn). */
export function useBonusChoice(productId: number | undefined) {
  const offer = useOffer(productId)
  const mine = useMyCourses()
  const [all, setAll] = useState<Record<number, number[]>>({})
  const choices = offer.data?.choices ?? []
  const max = offer.data?.choiceMax ?? 0
  // Khóa đang học không thời hạn thì tặng thêm cũng vô ích: máy chủ từ chối.
  const owned = new Set(mine.data?.filter((c) => c.status === 'ACTIVE' && !c.expiresAt).map((c) => c.courseId))
  const picked = (all[productId ?? 0] ?? []).filter((id) => choices.some((c) => c.id === id) && !owned.has(id)).sort((a, b) => a - b)
  return {
    offer: offer.data,
    ready: offer.isSuccess,
    failed: offer.isError,
    retry: () => void offer.refetch(),
    choices,
    max,
    owned,
    picked,
    missing: Math.min(max, choices.filter((c) => !owned.has(c.id)).length) - picked.length,
    toggle: (id: number) => setAll({ ...all, [productId ?? 0]: picked.includes(id) ? picked.filter((x) => x !== id) : [...picked, id] }),
    /** Phần thêm vào body POST /orders; không chọn thì không gửi. */
    body: productId != null && picked.length ? { [productId]: picked } : undefined,
  }
}

export function BonusPicker({ bonus }: { bonus: ReturnType<typeof useBonusChoice> }) {
  if (bonus.failed)
    return (
      <p role="alert" className="text-sm font-bold text-danger">
        Không tải được khóa mở kèm.{' '}
        <button type="button" onClick={bonus.retry} className="min-h-10 underline">
          Thử lại
        </button>
      </p>
    )
  const included = bonus.offer?.included ?? []
  return (
    <>
      {included.length > 0 && <p className="text-sm font-bold text-ink">Mở sẵn: {titles(included)}</p>}
      {bonus.max > 0 && (
        <fieldset className="flex min-w-0 flex-col gap-2">
          <legend className="text-sm font-extrabold text-ink">
            Chọn khóa tặng ({bonus.picked.length}/{bonus.max})
          </legend>
          {bonus.choices.map((c) => {
            const on = bonus.picked.includes(c.id)
            const owned = bonus.owned.has(c.id)
            return (
              <label key={c.id} className="flex min-h-12 items-center gap-3 rounded-sm border border-line px-3 py-2">
                <input type="checkbox" checked={on} disabled={owned || (!on && bonus.picked.length >= bonus.max)} onChange={() => bonus.toggle(c.id)} className="size-4 accent-brand" />
                <span className="min-w-0 flex-1 font-extrabold text-ink">{c.title}</span>
                {owned && <span className="text-xs font-bold text-ink-secondary">Đã có</span>}
              </label>
            )
          })}
          <p className="text-xs font-bold text-ink-secondary">Không đổi được sau khi mua.</p>
        </fieldset>
      )}
    </>
  )
}

/** Hỏi lại khi chưa chọn đủ, vì không đổi được sau khi mua. */
export function BonusConfirm({ bonus, onPay, onBack }: { bonus: ReturnType<typeof useBonusChoice>; onPay: () => void; onBack: () => void }) {
  return (
    <div role="alertdialog" aria-label="Chưa chọn đủ khóa tặng" className="flex flex-col gap-2 rounded-sm bg-brand-soft p-3 text-sm font-bold text-brand-ink">
      <p>
        Bạn mới chọn {bonus.picked.length}/{bonus.picked.length + bonus.missing} khóa tặng. Không đổi được sau khi mua.
      </p>
      <div className="flex flex-wrap gap-3">
        <button type="button" onClick={onPay} className="min-h-10 font-extrabold underline">
          Vẫn thanh toán
        </button>
        <button type="button" onClick={onBack} className="min-h-10 font-extrabold underline">
          Chọn thêm
        </button>
      </div>
    </div>
  )
}
