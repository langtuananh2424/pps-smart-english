import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { Button, ButtonLink, Field, Label, Select, Textarea } from '../../components/staff'
import { formatDays } from '../checkout/format'
import { AdminDialog, confirmDiscard, FieldError } from './AdminDialog'
import { commerceWrites, useCommerceWrite, useLinkProductOptions, type LinkProductOption } from './commerceApi'
import { Loading, RetryError, WriteError } from './ui'

const MAX_USES = 10_000
const EXPIRY_PRESETS = [1, 7, 30]

// datetime-local nhận giờ địa phương dạng YYYY-MM-DDTHH:mm, không kèm múi giờ.
const toLocalInput = (d: Date) => {
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`
}
const inDays = (n: number) => {
  const d = new Date(Date.now() + n * 86_400_000)
  d.setSeconds(0, 0)
  return toLocalInput(d)
}
const utcOffset = () => {
  const m = -new Date().getTimezoneOffset()
  return `GMT${m >= 0 ? '+' : '-'}${Math.floor(Math.abs(m) / 60)}${m % 60 ? `:${String(Math.abs(m) % 60).padStart(2, '0')}` : ''}`
}

const schema = z
  .object({
    productId: z.string().min(1, 'Vui lòng chọn gói được cấp'),
    maxUses: z.string().trim(),
    expiresAt: z.string().min(1, 'Vui lòng chọn hạn dùng link'),
    note: z.string().trim().max(500, 'Ghi chú tối đa 500 ký tự'),
  })
  .superRefine((v, ctx) => {
    const n = Number(v.maxUses)
    if (!/^\d+$/.test(v.maxUses) || n < 1 || n > MAX_USES) {
      ctx.addIssue({ code: 'custom', path: ['maxUses'], message: `Số lượt từ 1 đến ${MAX_USES.toLocaleString('vi-VN')}` })
    }
    if (v.expiresAt && !(Date.parse(v.expiresAt) > Date.now())) ctx.addIssue({ code: 'custom', path: ['expiresAt'], message: 'Hạn dùng phải ở tương lai' })
  })
type Values = z.infer<typeof schema>

export const productBenefit = (p: Pick<LinkProductOption, 'type' | 'accessDays' | 'aiQuota'>) =>
  p.type === 'LEVEL' ? (p.accessDays ? `học ${formatDays(p.accessDays)}` : 'học không thời hạn') : `${p.aiQuota ?? 0} lượt chấm AI`

// FR-COM-04: tạo link; URL chứa mã thô chỉ trả về một lần nên hiện ngay để sao chép.
export function LinkCreateDialog({ onClose }: { onClose: () => void }) {
  const options = useLinkProductOptions()
  const write = useCommerceWrite<{ id: number; url: string }>()
  const [created, setCreated] = useState<{ id: number; url: string } | null>(null)
  const [copy, setCopy] = useState<'idle' | 'done' | 'failed'>('idle')
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { productId: '', maxUses: '1', expiresAt: inDays(7), note: '' } })
  const { errors } = form.formState

  const submit = (v: Values) =>
    write.mutate(
      () => commerceWrites.createLink({ productId: Number(v.productId), maxUses: Number(v.maxUses), expiresAt: new Date(v.expiresAt).toISOString(), note: v.note.trim() || undefined }),
      { onSuccess: setCreated },
    )

  // Đọc isDirty lúc render để react-hook-form theo dõi trường này.
  const dirty = form.formState.isDirty
  const close = () => confirmDiscard(dirty) && onClose()

  async function copyUrl() {
    if (!created) return
    try {
      await navigator.clipboard.writeText(created.url)
      setCopy('done')
    } catch {
      const input = document.getElementById('link-url') as HTMLInputElement | null
      input?.select()
      setCopy('failed')
    }
  }

  if (created) {
    return (
      <AdminDialog title="Đã tạo link kích hoạt" onClose={() => confirmDiscard(copy !== 'done', 'Link chỉ hiện một lần. Bạn đã sao chép link chưa? Đóng lại sẽ không xem được link này nữa.') && onClose()}>
        <div className="rounded-[8px] bg-reward-bg p-3 text-[13px] font-semibold text-ink">
          Link chỉ hiện một lần. Hãy sao chép và gửi cho học viên ngay, sau khi đóng hộp thoại sẽ không xem lại được.
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="link-url">Link kích hoạt</Label>
          <div className="flex flex-col gap-2 sm:flex-row">
            <Field id="link-url" readOnly value={created.url} onFocus={(e) => e.currentTarget.select()} className="min-w-0 flex-1" />
            <Button variant="primary" onClick={copyUrl}>
              Sao chép link
            </Button>
          </div>
          <p role="status" aria-live="polite" className={`text-xs font-bold ${copy === 'failed' ? 'text-danger-fg' : 'text-success-fg'}`}>
            {copy === 'done' ? 'Đã sao chép link.' : copy === 'failed' ? 'Không sao chép tự động được. Link đã được chọn sẵn, hãy nhấn Ctrl+C để sao chép.' : ''}
          </p>
        </div>
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <ButtonLink to={`/quan-tri/link-kich-hoat/${created.id}`} onClick={onClose}>
            Xem chi tiết link
          </ButtonLink>
          <Button variant="primary" onClick={onClose}>
            Đã lưu link, đóng
          </Button>
        </div>
      </AdminDialog>
    )
  }

  const busy = write.isPending
  const product = options.data?.find((p) => String(p.id) === form.watch('productId'))
  return (
    <AdminDialog title="Tạo link kích hoạt" subtitle="Học viên mở link, đăng nhập và nhận gói miễn phí." onClose={close} busy={busy}>
      {options.isPending ? (
        <Loading text="Đang tải danh sách gói…" />
      ) : options.isError ? (
        <RetryError error={options.error} onRetry={() => options.refetch()} title="Không thể tải danh sách gói" />
      ) : options.data.length === 0 ? (
        <p className="font-semibold text-ink-secondary">Chưa có gói nào đang bán. Mở bán một gói ở mục Gói bán trước khi tạo link.</p>
      ) : (
        <form noValidate onSubmit={form.handleSubmit(submit)} className="flex flex-col gap-4">
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="l-product">Gói được cấp</Label>
            <Select id="l-product" aria-invalid={!!errors.productId} aria-describedby={errors.productId ? 'l-product-err' : product ? 'l-product-hint' : undefined} {...form.register('productId')}>
              <option value="">Chọn gói</option>
              {options.data.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name} · {productBenefit(p)}
                </option>
              ))}
            </Select>
            {product && (
              <p id="l-product-hint" className="text-xs text-ink-secondary">
                Người dùng link nhận {productBenefit(product)}
                {product.type === 'LEVEL' ? ', tính từ lúc kích hoạt' : ''}.
              </p>
            )}
            <FieldError id="l-product-err" message={errors.productId?.message} />
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="l-uses">Số lượt dùng tối đa</Label>
              <Field id="l-uses" inputMode="numeric" aria-invalid={!!errors.maxUses} aria-describedby={errors.maxUses ? 'l-uses-err' : 'l-uses-hint'} {...form.register('maxUses')} />
              <p id="l-uses-hint" className="text-xs text-ink-secondary">
                Mỗi tài khoản chỉ dùng được một lần.
              </p>
              <FieldError id="l-uses-err" message={errors.maxUses?.message} />
            </div>
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="l-exp">Hạn dùng link</Label>
              <Field id="l-exp" type="datetime-local" aria-invalid={!!errors.expiresAt} aria-describedby={errors.expiresAt ? 'l-exp-err' : 'l-exp-hint'} {...form.register('expiresAt')} />
              <p id="l-exp-hint" className="text-xs text-ink-secondary">
                Theo giờ trên máy bạn ({utcOffset()}).
              </p>
              <div className="flex flex-wrap gap-1.5" role="group" aria-label="Chọn nhanh hạn dùng">
                {EXPIRY_PRESETS.map((d) => (
                  <button
                    key={d}
                    type="button"
                    onClick={() => form.setValue('expiresAt', inDays(d), { shouldValidate: form.formState.isSubmitted })}
                    className="min-h-11 md:min-h-9 rounded-full border border-line px-3 text-xs font-bold text-ink-secondary hover:bg-page"
                  >
                    {d} ngày nữa
                  </button>
                ))}
              </div>
              <FieldError id="l-exp-err" message={errors.expiresAt?.message} />
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <Label htmlFor="l-note">Ghi chú · Không bắt buộc</Label>
            <Textarea id="l-note" rows={2} maxLength={500} placeholder="Ví dụ: Lớp khai giảng tháng 12, gửi qua Zalo nhóm" aria-invalid={!!errors.note} aria-describedby={errors.note ? 'l-note-err' : undefined} {...form.register('note')} />
            <FieldError id="l-note-err" message={errors.note?.message} />
          </div>
          <p className="text-xs font-semibold text-ink-secondary">Sẽ ghi nhật ký (gói, số lượt, hạn dùng, ghi chú). Mã trong link không được lưu lại.</p>

          {write.error != null && <WriteError error={write.error} />}
          <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
            <Button onClick={close} disabled={busy}>
              Hủy
            </Button>
            <Button type="submit" variant="primary" disabled={busy}>
              {busy ? 'Đang tạo…' : 'Tạo link'}
            </Button>
          </div>
        </form>
      )}
    </AdminDialog>
  )
}
