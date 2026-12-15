import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useRef, useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../../auth/formErrors'
import { ApiError } from '../../../lib/api'
import { useMyPermissions } from '../api'
import type { StudentDetail } from '../studentsApi'
import { Button, Card, Select } from '../../../components/staff'
import { FieldText, reasonSchema, staffLabel } from '../ui'
import { supportWrites, useSupportAction } from './api'

// Backend chỉ từ chối đơn đã hủy; đơn hết hạn vẫn kích hoạt được (khách chuyển khoản trễ)
const unpaidOrders = (s: StudentDetail) => s.orders.filter((o) => o.status !== 'PAID' && o.status !== 'CANCELLED')

type Kind = 'activate' | 'bonus' | 'unlock' | 'resend'
const TITLE: Record<Kind, string> = { activate: 'Kích hoạt khóa thủ công', bonus: 'Cộng lượt bù', unlock: 'Mở khóa tài khoản', resend: 'Gửi lại email xác thực' }
// Lỗi theo mã API; mã khác thì hiện thông điệp máy chủ.
const ERRORS: Record<string, string> = {
  order_not_found: 'Không tìm thấy đơn hàng với mã này.',
  order_cancelled: 'Đơn đã hủy, không kích hoạt được.',
  order_already_paid: 'Đơn đã được thanh toán và kích hoạt.',
  not_locked: 'Tài khoản này không bị khóa.',
  already_verified: 'Email đã được xác thực.',
  student_not_found: 'Không tìm thấy học viên.',
  account_deleted: 'Học viên đã tự xóa tài khoản.',
}

const schemaFor = (kind: Kind) =>
  z.object({
    // Gửi lại email không đổi dữ liệu nên backend không nhận lý do.
    reason: kind === 'resend' ? z.string() : reasonSchema.shape.reason,
    orderCode: kind === 'activate' ? z.string().trim().min(1, 'Vui lòng chọn đơn') : z.string(),
    amount: kind === 'bonus' ? z.string().regex(/^\d+$/, 'Nhập số nguyên').refine((v) => +v >= 1 && +v <= 500, 'Từ 1 đến 500 lượt mỗi lần') : z.string(),
  })
type Values = z.infer<ReturnType<typeof schemaFor>>

function ActionDialog({ kind, student, onClose, onDone }: { kind: Kind; student: StudentDetail; onClose: () => void; onDone: (msg: string) => void }) {
  const ref = useRef<HTMLDivElement>(null)
  const [formError, setFormError] = useState('')
  const form = useForm<Values>({ resolver: zodResolver(schemaFor(kind)), defaultValues: { reason: '', orderCode: '', amount: '' } })
  const { errors, isSubmitting } = form.formState
  const id = student.student.id
  const run = useSupportAction(async (v: Values) => {
    if (kind === 'activate') return supportWrites.activate(v.orderCode, v.reason)
    if (kind === 'bonus') return supportWrites.bonus(id, +v.amount, v.reason)
    if (kind === 'unlock') return supportWrites.unlock(id, v.reason)
    return supportWrites.resend(id)
  })

  useEffect(() => {
    ref.current?.focus()
    const esc = (e: KeyboardEvent) => e.key === 'Escape' && !isSubmitting && onClose()
    window.addEventListener('keydown', esc)
    return () => window.removeEventListener('keydown', esc)
  }, [isSubmitting, onClose])

  const submit = form.handleSubmit(async (v) => {
    setFormError('')
    try {
      await run.mutateAsync(v)
      onDone(`${TITLE[kind]}: đã thực hiện.`)
    } catch (e) {
      const code = e instanceof ApiError ? e.code : ''
      const msg = ERRORS[code] ?? (e instanceof ApiError && e.status === 403 ? 'Bạn không có quyền thực hiện thao tác này.' : applyApiError(e, form.setError, ['reason', 'amount']))
      if (msg) setFormError(msg)
    }
  })

  return (
    <div className="fixed inset-0 z-30 grid place-items-center overflow-y-auto bg-ink/50 p-4">
      <div ref={ref} tabIndex={-1} role="dialog" aria-modal="true" aria-labelledby="act-title" className="flex w-full max-w-lg flex-col gap-4 rounded-[12px] bg-surface p-5 outline-none md:p-6">
        <header className="flex flex-col gap-1">
          <h2 id="act-title" className="text-[18px] font-extrabold text-ink">
            {TITLE[kind]}
          </h2>
          <p className="text-[13px] text-ink-secondary">Kiểm tra đúng học viên trước khi xác nhận: {student.student.username}{student.student.email && <> (<span>{student.student.email}</span>)</>}</p>
        </header>
        <form onSubmit={submit} noValidate className="flex flex-col gap-4">
          {kind === 'activate' && (
            // Chỉ chọn trong đơn chưa thanh toán của chính học viên đang xem.
            <div className="flex flex-col gap-1.5">
              <label htmlFor="orderCode" className={staffLabel}>
                Mã đơn
              </label>
              <Select id="orderCode" aria-invalid={!!errors.orderCode} {...form.register('orderCode')}>
                <option value="">Chọn đơn chưa thanh toán</option>
                {unpaidOrders(student).map((o) => (
                  <option key={o.code} value={o.code}>
                    {o.code}
                  </option>
                ))}
              </Select>
              {errors.orderCode && (
                <p role="alert" className="text-xs font-bold text-danger-fg">
                  {errors.orderCode.message}
                </p>
              )}
            </div>
          )}
          {kind === 'bonus' && <FieldText id="amount" label="Lượt bù" reg={form.register('amount')} error={errors.amount} placeholder="1 đến 500" />}
          {kind === 'resend' ? (
            <p className="text-[13px] text-ink-secondary">Hệ thống gửi email xác thực mới tới địa chỉ trên (tối đa 3 lần mỗi giờ).</p>
          ) : (
            <>
              <FieldText id="reason" label="Lý do · Bắt buộc" reg={form.register('reason')} error={errors.reason} placeholder="Nhập lý do" />
              <section aria-label="Nhật ký" className="rounded-[8px] bg-reward-bg p-3">
                <p className="text-[13px] font-bold text-ink">Sẽ ghi nhật ký</p>
                <p className="text-xs text-ink-secondary">Nhật ký lưu người thực hiện và lý do.</p>
              </section>
            </>
          )}
          {formError && (
            <p role="alert" className="text-[13px] font-bold text-danger-fg">
              {formError}
            </p>
          )}
          <div className="flex justify-end gap-3">
            <Button onClick={onClose} disabled={isSubmitting}>
              Hủy
            </Button>
            <Button type="submit" variant="primary" disabled={isSubmitting}>
              {isSubmitting ? 'Đang xử lý…' : 'Xác nhận'}
            </Button>
          </div>
        </form>
      </div>
    </div>
  )
}

// FR-SUP-03: bốn thao tác hỗ trợ, chỉ hiện khi có quyền student.support. Mở khóa chỉ khi tài khoản đang khóa; gửi lại email chỉ khi có email và chưa xác thực.
// Tài khoản học viên đã tự xóa chỉ còn để tra cứu, backend từ chối mọi thao tác (409 account_deleted).
export function StudentActions({ student }: { student: StudentDetail }) {
  const can = useMyPermissions().data?.has('student.support')
  const [open, setOpen] = useState<Kind | null>(null)
  const [done, setDone] = useState('')
  if (!can) return null
  if (student.student.status === 'DELETED')
    return (
      <Card title="Thao tác hỗ trợ">
        <p className="text-[13px] text-ink-secondary">Học viên đã tự xóa tài khoản. Hồ sơ chỉ còn để tra cứu.</p>
      </Card>
    )
  const noOrders = unpaidOrders(student).length === 0
  const kinds: Kind[] = ['activate', 'bonus', ...(student.student.status === 'LOCKED' ? (['unlock'] as const) : []), ...(student.student.emailVerified || !student.student.email ? [] : (['resend'] as const))]

  return (
    <Card title="Thao tác hỗ trợ">
      <div className="flex flex-col items-stretch gap-2">
        {kinds.map((k) => (
          <Button key={k} disabled={k === 'activate' && noOrders} onClick={() => { setDone(''); setOpen(k) }}>
            {TITLE[k]}
          </Button>
        ))}
      </div>
      {noOrders && (
        <p className="mt-3 text-xs text-ink-secondary">Học viên chưa có đơn chờ thanh toán.</p>
      )}
      {done && (
        <p role="status" className="mt-3 text-[13px] font-bold text-ink">
          {done}
        </p>
      )}
      {open && <ActionDialog kind={open} student={student} onClose={() => setOpen(null)} onDone={(m) => { setOpen(null); setDone(m) }} />}
    </Card>
  )
}
