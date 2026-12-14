import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { Button, Field, Label, Select, Textarea } from '../../components/staff'
import { formatDays, formatVnd } from '../checkout/format'
import { AdminDialog, confirmDiscard, FieldError } from './AdminDialog'
import { commerceWrites, useCommerceWrite, type AdminProduct, type LevelOption, type ProductPatch, type ProductType } from './commerceApi'
import { WriteError } from './ui'

const MAX_PRICE = 1_000_000_000
const MAX_DAYS = 3650
const MAX_QUOTA = 100_000
export const DAY_PRESETS = [30, 90, 180, 365]

const digits = /^\d+$/
const schema = z
  .object({
    mode: z.enum(['create', 'edit']),
    type: z.enum(['LEVEL', 'AI_ADDON']),
    levelId: z.string(),
    name: z.string().trim(),
    price: z.string().trim(),
    days: z.string().trim(),
    quota: z.string().trim(),
    reason: z.string().trim(),
  })
  .superRefine((v, ctx) => {
    // Kiểm hết trong superRefine để mọi lỗi hiện cùng lúc (refine không chạy khi trường cơ bản đã lỗi).
    const bad = (path: string, message: string) => ctx.addIssue({ code: 'custom', path: [path], message })
    if (!v.name) bad('name', 'Vui lòng nhập tên gói')
    else if (v.name.length > 200) bad('name', 'Tên gói tối đa 200 ký tự')
    if (v.reason.length > 500) bad('reason', 'Lý do tối đa 500 ký tự')
    if (!digits.test(v.price) || Number(v.price) > MAX_PRICE) bad('price', `Nhập giá là số nguyên từ 0 đến ${MAX_PRICE.toLocaleString('vi-VN')}`)
    if (v.type === 'LEVEL') {
      if (v.mode === 'create' && !v.levelId) bad('levelId', 'Vui lòng chọn cấp độ')
      if (!digits.test(v.days) || Number(v.days) < 1 || Number(v.days) > MAX_DAYS) bad('days', `Thời hạn từ 1 đến ${MAX_DAYS} ngày`)
    } else if (!digits.test(v.quota) || Number(v.quota) < 1 || Number(v.quota) > MAX_QUOTA) {
      bad('quota', `Số lượt từ 1 đến ${MAX_QUOTA.toLocaleString('vi-VN')}`)
    }
    if (v.mode === 'edit' && !v.reason) bad('reason', 'Vui lòng nhập lý do thay đổi')
  })
type Values = z.infer<typeof schema>

export const periodLabel = (o: Pick<LevelOption, 'aiPeriod' | 'aiPeriodQuota'>) => `${o.aiPeriodQuota} lượt/${o.aiPeriod === 'WEEK' ? 'tuần' : 'tháng'}`

// FR-COM-07, D-127: tạo/sửa gói. Gói đã có đơn hoặc link (inUse) chỉ đổi được tên và giá.
export function ProductFormDialog({
  product,
  levels,
  initialType = 'LEVEL',
  initialLevelId,
  onClose,
  onSaved,
}: {
  product?: AdminProduct
  levels: LevelOption[]
  initialType?: ProductType
  initialLevelId?: number
  onClose: () => void
  onSaved: (p: AdminProduct, created: boolean) => void
}) {
  const edit = !!product
  const write = useCommerceWrite<AdminProduct>()
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      mode: edit ? 'edit' : 'create',
      type: product?.type ?? initialType,
      levelId: String(product?.levelIds[0] ?? initialLevelId ?? ''),
      name: product?.name ?? '',
      price: product ? String(product.priceVnd) : '',
      days: String(product?.accessDays ?? ''),
      quota: String(product?.aiQuota ?? ''),
      reason: '',
    },
  })
  const { errors } = form.formState
  const type = form.watch('type')
  const levelId = form.watch('levelId')
  const price = form.watch('price')
  const days = form.watch('days')
  const level = levels.find((l) => String(l.levelId) === levelId)
  const locked = !!product?.inUse
  const courses = [...new Map(levels.map((l) => [l.courseId, l.courseTitle])).entries()]

  function submit(v: Values) {
    const reason = v.reason.trim()
    if (!product) {
      const body =
        v.type === 'LEVEL'
          ? { type: v.type, name: v.name.trim(), priceVnd: Number(v.price), accessDays: Number(v.days), levelIds: [Number(v.levelId)] }
          : { type: v.type, name: v.name.trim(), priceVnd: Number(v.price), aiQuota: Number(v.quota) }
      write.mutate(() => commerceWrites.createProduct(body, reason || undefined), { onSuccess: (p) => onSaved(p, true) })
      return
    }
    const patch: ProductPatch = {}
    if (v.name.trim() !== product.name) patch.name = v.name.trim()
    if (Number(v.price) !== product.priceVnd) patch.priceVnd = Number(v.price)
    if (!locked && product.type === 'LEVEL' && Number(v.days) !== product.accessDays) patch.accessDays = Number(v.days)
    if (!locked && product.type === 'AI_ADDON' && Number(v.quota) !== product.aiQuota) patch.aiQuota = Number(v.quota)
    if (Object.keys(patch).length === 0) {
      form.setError('name', { message: 'Chưa có thay đổi nào để lưu' })
      return
    }
    write.mutate(() => commerceWrites.patchProduct(product.id, patch, reason), { onSuccess: (p) => onSaved(p, false) })
  }

  // Đọc isDirty lúc render để react-hook-form theo dõi trường này.
  const dirty = form.formState.isDirty
  const close = () => confirmDiscard(dirty) && onClose()
  const busy = write.isPending
  const desc = (id: string, err?: string, hint?: boolean) => [err ? `${id}-err` : '', hint ? `${id}-hint` : ''].filter(Boolean).join(' ') || undefined

  return (
    <AdminDialog title={edit ? 'Sửa gói bán' : 'Tạo gói bán'} subtitle={product ? product.name : 'Giá và quyền lợi người mua nhận được.'} onClose={close} busy={busy} wide>
      <form noValidate onSubmit={form.handleSubmit(submit)} className="flex flex-col gap-4">
        {!edit && (
          <fieldset className="flex flex-col gap-1.5">
            <legend className="mb-1.5 text-xs font-bold text-ink-secondary">Loại gói</legend>
            <div className="grid gap-2 sm:grid-cols-2">
              {(
                [
                  ['LEVEL', 'Gói khóa học', 'Mở một cấp độ trong thời hạn'],
                  ['AI_ADDON', 'Gói thêm lượt chấm AI', 'Cộng lượt chấm, không có thời hạn'],
                ] as const
              ).map(([value, label, hint]) => (
                <label key={value} className="flex min-h-11 cursor-pointer items-start gap-2 rounded-[8px] border border-line p-3 has-[:checked]:border-brand has-[:checked]:bg-brand-soft">
                  <input type="radio" value={value} className="mt-0.5 accent-brand-strong" {...form.register('type')} />
                  <span className="flex flex-col">
                    <span className="text-[13px] font-bold text-ink">{label}</span>
                    <span className="text-xs text-ink-secondary">{hint}</span>
                  </span>
                </label>
              ))}
            </div>
          </fieldset>
        )}

        {type === 'LEVEL' && !edit && (
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="p-level">Cấp độ</Label>
            <Select id="p-level" aria-invalid={!!errors.levelId} aria-describedby={desc('p-level', errors.levelId?.message, !!level)} {...form.register('levelId')}>
              <option value="">Chọn cấp độ</option>
              {courses.map(([courseId, courseTitle]) => (
                <optgroup key={courseId} label={courseTitle}>
                  {levels
                    .filter((l) => l.courseId === courseId)
                    .map((l) => (
                      <option key={l.levelId} value={l.levelId}>
                        {l.levelTitle}
                        {l.levelStatus !== 'PUBLISHED' ? ' (bản nháp)' : ''}
                      </option>
                    ))}
                </optgroup>
              ))}
            </Select>
            {level && (
              <p id="p-level-hint" className="text-xs text-ink-secondary">
                Khóa {level.courseTitle} tặng {periodLabel(level)} cho người học (cài ở CMS khóa học).
                {level.levelStatus !== 'PUBLISHED' && ' Cấp độ chưa xuất bản nên học viên chưa mua được.'}
              </p>
            )}
            <FieldError id="p-level-err" message={errors.levelId?.message} />
          </div>
        )}

        <div className="flex flex-col gap-1.5">
          <Label htmlFor="p-name">Tên gói</Label>
          <Field id="p-name" maxLength={200} placeholder="Ví dụ: IELTS Foundation 6 tháng" aria-invalid={!!errors.name} aria-describedby={desc('p-name', errors.name?.message)} {...form.register('name')} />
          <FieldError id="p-name-err" message={errors.name?.message} />
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="p-price">Giá (VND)</Label>
            <Field id="p-price" inputMode="numeric" placeholder="Ví dụ: 1490000" aria-invalid={!!errors.price} aria-describedby={desc('p-price', errors.price?.message, true)} {...form.register('price')} />
            <p id="p-price-hint" className="text-xs text-ink-secondary">
              {digits.test(price.trim()) ? `Hiển thị: ${formatVnd(Number(price))}` : 'Số nguyên, không dấu chấm.'} {edit && 'Đơn đã tạo giữ giá cũ.'}
            </p>
            <FieldError id="p-price-err" message={errors.price?.message} />
          </div>

          {type === 'LEVEL' ? (
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="p-days">Thời hạn (ngày)</Label>
              <Field id="p-days" inputMode="numeric" readOnly={locked} aria-invalid={!!errors.days} aria-describedby={desc('p-days', errors.days?.message, true)} {...form.register('days')} />
              <p id="p-days-hint" className="text-xs text-ink-secondary">
                {locked ? 'Gói đã có người mua hoặc link dùng nên không đổi được thời hạn.' : digits.test(days.trim()) && Number(days) > 0 ? `Tính là ${formatDays(Number(days))} kể từ lúc kích hoạt.` : 'Tính từ lúc kích hoạt.'}
              </p>
              {!locked && (
                <div className="flex flex-wrap gap-1.5" role="group" aria-label="Chọn nhanh thời hạn">
                  {DAY_PRESETS.map((d) => (
                    <button
                      key={d}
                      type="button"
                      onClick={() => form.setValue('days', String(d), { shouldValidate: form.formState.isSubmitted })}
                      aria-pressed={days === String(d)}
                      className="min-h-11 md:min-h-9 rounded-full border border-line px-3 text-xs font-bold text-ink-secondary aria-pressed:border-brand aria-pressed:bg-brand-soft aria-pressed:text-brand-strong"
                    >
                      {formatDays(d)}
                    </button>
                  ))}
                </div>
              )}
              <FieldError id="p-days-err" message={errors.days?.message} />
            </div>
          ) : (
            <div className="flex flex-col gap-1.5">
              <Label htmlFor="p-quota">Số lượt chấm AI</Label>
              <Field id="p-quota" inputMode="numeric" readOnly={locked} aria-invalid={!!errors.quota} aria-describedby={desc('p-quota', errors.quota?.message, locked)} {...form.register('quota')} />
              {locked && (
                <p id="p-quota-hint" className="text-xs text-ink-secondary">
                  Gói đã có người mua hoặc link dùng nên không đổi được số lượt.
                </p>
              )}
              <FieldError id="p-quota-err" message={errors.quota?.message} />
            </div>
          )}
        </div>

        <div className="flex flex-col gap-1.5">
          <Label htmlFor="p-reason">{edit ? 'Lý do · Bắt buộc' : 'Lý do · Không bắt buộc'}</Label>
          <Textarea id="p-reason" rows={2} maxLength={500} placeholder="Ví dụ: Điều chỉnh giá khuyến mãi tháng 12" aria-invalid={!!errors.reason} aria-describedby={desc('p-reason', errors.reason?.message)} {...form.register('reason')} />
          <FieldError id="p-reason-err" message={errors.reason?.message} />
          <p className="text-xs font-semibold text-ink-secondary">Sẽ ghi nhật ký.</p>
        </div>

        {write.error != null && <WriteError error={write.error} />}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Button onClick={close} disabled={busy}>
            Hủy
          </Button>
          <Button type="submit" variant="primary" disabled={busy}>
            {busy ? 'Đang lưu…' : edit ? 'Lưu thay đổi' : 'Tạo gói'}
          </Button>
        </div>
      </form>
    </AdminDialog>
  )
}
