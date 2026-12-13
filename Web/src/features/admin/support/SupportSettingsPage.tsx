import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useFieldArray, useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../../auth/formErrors'
import { Button, Card, Field, IconButton, Label, PageHeader, Select, Textarea, staffIcon } from '../../../components/staff'
import { LeaveGuard } from '../../practice/LeaveGuard'
import { useMyPermissions } from '../api'
import { Loading, RetryError } from '../ui'
import { useSaveSupportSettings, useSupportSettings, type SupportSettings } from './api'

export const DAYS = ['Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy', 'Chủ nhật'] // dayOfWeek 1..7
const ZONES = ['Asia/Ho_Chi_Minh', 'Asia/Bangkok', 'Asia/Singapore', 'Asia/Tokyo', 'Australia/Sydney', 'Europe/London', 'America/New_York']
const DEFAULT_ZONE = 'Asia/Ho_Chi_Minh'
const HHMM = /^([01]\d|2[0-3]):[0-5]\d$/

// Khớp kiểm tra của backend (TicketDtos.UpdateSettings): hai giá trị này thành href ở trang khách.
const schema = z
  .object({
    timezone: z.string(),
    etaMessage: z.string().trim().max(300, 'Tối đa 300 ký tự'),
    zaloUrl: z.string().trim().max(300, 'Tối đa 300 ký tự').refine((v) => v === '' || /^https:\/\/[^\s<>"]+$/i.test(v), 'Link Zalo phải bắt đầu bằng https://'),
    hotline: z.string().trim().max(50, 'Tối đa 50 ký tự').refine((v) => v === '' || (/^[\d+().\s-]+$/.test(v) && /\d/.test(v)), 'Hotline chỉ gồm chữ số, dấu + ( ) . - và khoảng trắng'),
    hours: z
      .array(
        z
          .object({ dayOfWeek: z.string(), open: z.string().regex(HHMM, 'Giờ dạng HH:mm'), close: z.string().regex(HHMM, 'Giờ dạng HH:mm') })
          .refine((h) => !HHMM.test(h.open) || !HHMM.test(h.close) || h.open < h.close, { path: ['close'], message: 'Giờ đóng phải sau giờ mở' }),
      )
      .max(50, 'Tối đa 50 khung giờ'),
  })
  .superRefine((v, ctx) => {
    // Khung giờ cùng ngày không chồng nhau: báo ở khung bắt đầu sau.
    v.hours.forEach((a, i) =>
      v.hours.forEach((b, j) => {
        if (j < i && a.dayOfWeek === b.dayOfWeek && a.open < b.close && b.open < a.close) {
          ctx.addIssue({ code: 'custom', path: ['hours', i, 'open'], message: `Chồng với khung ${b.open}–${b.close} cùng ngày` })
        }
      }),
    )
  })
type Values = z.infer<typeof schema>

const toValues = (s: SupportSettings): Values => ({
  timezone: s.timezone ?? DEFAULT_ZONE,
  etaMessage: s.etaMessage ?? '',
  zaloUrl: s.zaloUrl ?? '',
  hotline: s.hotline ?? '',
  hours: s.hours.map((h) => ({ dayOfWeek: String(h.dayOfWeek), open: h.open.slice(0, 5), close: h.close.slice(0, 5) })),
})

// D-128, FR-SUP-02: giờ làm việc, thời gian phản hồi dự kiến, Zalo và hotline. Xem với ticket.manage, sửa với support.configure.
export function SupportSettingsPage() {
  const q = useSupportSettings()
  const perms = useMyPermissions()
  const canEdit = !!perms.data?.has('support.configure')
  return (
    <>
      <PageHeader
        title="Cài đặt hỗ trợ"
        subtitle="Giờ trực, thời gian phản hồi và kênh liên hệ hiển thị cho học viên và khách."
        breadcrumb={[{ label: 'Ticket hỗ trợ', to: '/quan-tri/ticket' }, { label: 'Cài đặt hỗ trợ' }]}
      />
      {q.isPending || perms.isPending ? (
        <Loading text="Đang tải cài đặt…" />
      ) : q.isError ? (
        <RetryError error={q.error} onRetry={() => q.refetch()} title="Không thể tải cài đặt hỗ trợ" />
      ) : (
        <SettingsForm initial={q.data} canEdit={canEdit} />
      )}
    </>
  )
}

const FIELDS = ['timezone', 'etaMessage', 'zaloUrl', 'hotline', 'hours'] as const

function SettingsForm({ initial, canEdit }: { initial: SupportSettings; canEdit: boolean }) {
  const save = useSaveSupportSettings()
  const [msg, setMsg] = useState('')
  const [saved, setSaved] = useState(false)
  const { register, control, handleSubmit, setError, reset, formState: { errors, isDirty } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: toValues(initial),
  })
  const hours = useFieldArray({ control, name: 'hours' })
  const zones = ZONES.includes(initial.timezone ?? '') || !initial.timezone ? ZONES : [initial.timezone, ...ZONES]

  const submit = handleSubmit((v) => {
    setMsg('')
    setSaved(false)
    const body: SupportSettings = {
      timezone: v.timezone,
      etaMessage: v.etaMessage,
      zaloUrl: v.zaloUrl,
      hotline: v.hotline,
      hours: v.hours.map((h) => ({ dayOfWeek: Number(h.dayOfWeek), open: h.open, close: h.close })),
    }
    save.mutate(body, {
      onSuccess: (s) => {
        reset(toValues(s)) // hết "chưa lưu" để rời trang không bị hỏi
        setSaved(true)
      },
      onError: (e) => setMsg(applyApiError(e, setError, FIELDS)),
    })
  })

  const err = (id: string, e?: { message?: string }) =>
    e?.message ? (
      <p id={`${id}-err`} role="alert" className="mt-1 text-xs font-bold text-danger-fg">
        {e.message}
      </p>
    ) : null
  const aria = (id: string, e?: { message?: string }, hint?: boolean) => ({
    'aria-invalid': !!e?.message,
    'aria-describedby': [e?.message ? `${id}-err` : '', hint ? `${id}-hint` : ''].filter(Boolean).join(' ') || undefined,
  })

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <LeaveGuard active={canEdit && isDirty && !save.isPending} title="Rời trang khi chưa lưu?" note="Các thay đổi cài đặt hỗ trợ chưa lưu sẽ mất." />
      {!canEdit && (
        <p role="note" className="rounded-[8px] bg-subtle px-3 py-2 text-[13px] font-semibold text-ink-secondary">
          Bạn đang xem cài đặt. Chỉ quản trị viên có quyền cấu hình hỗ trợ mới sửa được.
        </p>
      )}
      <fieldset disabled={!canEdit} className="grid gap-4 lg:grid-cols-2">
        <Card title="Kênh liên hệ">
          <div className="flex flex-col gap-4">
            <div>
              <Label htmlFor="zaloUrl">Link Zalo</Label>
              <Field id="zaloUrl" type="url" inputMode="url" placeholder="https://zalo.me/…" {...aria('zaloUrl', errors.zaloUrl, true)} {...register('zaloUrl')} />
              {err('zaloUrl', errors.zaloUrl) ?? (
                <p id="zaloUrl-hint" className="mt-1 text-xs text-ink-secondary">Để trống thì ẩn nút “Mở Zalo”.</p>
              )}
            </div>
            <div>
              <Label htmlFor="hotline">Hotline</Label>
              <Field id="hotline" type="tel" inputMode="tel" autoComplete="off" {...aria('hotline', errors.hotline, true)} {...register('hotline')} />
              {err('hotline', errors.hotline) ?? (
                <p id="hotline-hint" className="mt-1 text-xs text-ink-secondary">Để trống thì ẩn nút “Gọi hotline”.</p>
              )}
            </div>
            <div>
              <Label htmlFor="etaMessage">Thời gian phản hồi dự kiến</Label>
              <Textarea id="etaMessage" rows={2} placeholder="Ví dụ: Nhân viên phản hồi trong 1 ngày làm việc." {...aria('etaMessage', errors.etaMessage, true)} {...register('etaMessage')} />
              {err('etaMessage', errors.etaMessage) ?? (
                <p id="etaMessage-hint" className="mt-1 text-xs text-ink-secondary">Hiện cho học viên khi gửi yêu cầu, nhất là ngoài giờ.</p>
              )}
            </div>
          </div>
        </Card>
        <Card title="Giờ làm việc">
          <div className="flex flex-col gap-3">
            <div className="sm:max-w-xs">
              <Label htmlFor="timezone">Múi giờ</Label>
              <Select id="timezone" {...aria('timezone', errors.timezone)} {...register('timezone')}>
                {zones.map((z) => (
                  <option key={z} value={z}>
                    {z}
                  </option>
                ))}
              </Select>
              {err('timezone', errors.timezone)}
            </div>
            {hours.fields.length === 0 ? (
              <p className="text-[13px] font-semibold text-ink-secondary">Chưa cài giờ: học viên luôn thấy “Nhân viên đang trực”.</p>
            ) : (
              <ul className="flex flex-col gap-2" aria-label="Khung giờ làm việc">
                {hours.fields.map((f, i) => {
                  const e = errors.hours?.[i]
                  const n = `hours-${i}`
                  return (
                    <li key={f.id} className="grid grid-cols-[1fr_auto] gap-2 rounded-[8px] border border-line p-2 sm:grid-cols-[1.3fr_1fr_1fr_auto] sm:items-start">
                      <Select aria-label={`Ngày của khung ${i + 1}`} className="col-span-2 sm:col-span-1" {...register(`hours.${i}.dayOfWeek`)}>
                        {DAYS.map((d, k) => (
                          <option key={d} value={String(k + 1)}>
                            {d}
                          </option>
                        ))}
                      </Select>
                      <div>
                        <Field type="time" aria-label={`Giờ mở khung ${i + 1}`} {...aria(`${n}-open`, e?.open)} {...register(`hours.${i}.open`)} />
                        {err(`${n}-open`, e?.open)}
                      </div>
                      <div>
                        <Field type="time" aria-label={`Giờ đóng khung ${i + 1}`} {...aria(`${n}-close`, e?.close)} {...register(`hours.${i}.close`)} />
                        {err(`${n}-close`, e?.close)}
                      </div>
                      <IconButton type="button" icon={staffIcon.delete} aria-label={`Xóa khung ${i + 1}`} onClick={() => hours.remove(i)} className="col-start-2 row-start-2 sm:col-start-auto sm:row-start-auto" />
                    </li>
                  )
                })}
              </ul>
            )}
            {err('hours', errors.hours?.root ?? (errors.hours as { message?: string } | undefined))}
            <Button
              type="button"
              icon={staffIcon.plus}
              onClick={() => {
                const last = hours.fields.at(-1)
                // Thêm ngày kế tiếp với cùng giờ cho nhanh khi nhập cả tuần.
                const day = last ? String((Number(last.dayOfWeek) % 7) + 1) : '1'
                hours.append({ dayOfWeek: day, open: last?.open ?? '08:00', close: last?.close ?? '17:00' })
              }}
              className="self-start"
            >
              Thêm khung giờ
            </Button>
          </div>
        </Card>
      </fieldset>
      <div aria-live="polite">
        {msg && (
          <p role="alert" className="text-[13px] font-bold text-danger-fg">
            {msg}
          </p>
        )}
        {saved && !isDirty && (
          <p role="status" className="text-[13px] font-bold text-brand-strong">
            Đã lưu cài đặt hỗ trợ.
          </p>
        )}
      </div>
      {canEdit && (
        <div className="flex flex-wrap gap-2">
          <Button type="submit" variant="primary" disabled={save.isPending}>
            {save.isPending ? 'Đang lưu…' : 'Lưu cài đặt'}
          </Button>
          <Button type="button" disabled={!isDirty || save.isPending} onClick={() => reset()}>
            Hoàn tác
          </Button>
        </div>
      )}
    </form>
  )
}
