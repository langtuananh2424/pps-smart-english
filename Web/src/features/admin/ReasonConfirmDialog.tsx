import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import type { ReactNode } from 'react'
import { Button, Label, Textarea } from '../../components/staff'
import { AdminDialog, FieldError } from './AdminDialog'
import { reasonSchema, WriteError } from './ui'

// Xác nhận một thao tác ghi cần lý do (FORM-04/05): nêu hệ quả, lý do bắt buộc, báo trước sẽ ghi nhật ký.
export function ReasonConfirmDialog({
  title,
  subtitle,
  consequence,
  confirmLabel,
  danger,
  busy,
  error,
  onConfirm,
  onClose,
}: {
  title: string
  subtitle?: ReactNode
  consequence: ReactNode
  confirmLabel: string
  danger?: boolean
  busy: boolean
  error: unknown
  onConfirm: (reason: string) => void
  onClose: () => void
}) {
  const form = useForm<{ reason: string }>({ resolver: zodResolver(reasonSchema), defaultValues: { reason: '' } })
  const err = form.formState.errors.reason?.message
  return (
    <AdminDialog title={title} subtitle={subtitle} onClose={onClose} busy={busy}>
      <form noValidate onSubmit={form.handleSubmit((v) => onConfirm(v.reason.trim()))} className="flex flex-col gap-4">
        <div className={`rounded-[8px] p-3 text-[13px] font-semibold ${danger ? 'bg-danger-bg text-danger-fg' : 'bg-subtle text-ink'}`}>{consequence}</div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="confirm-reason">Lý do · Bắt buộc</Label>
          <Textarea
            id="confirm-reason"
            rows={3}
            maxLength={500}
            placeholder="Nhập lý do để lưu vào nhật ký"
            aria-invalid={!!err}
            aria-describedby={err ? 'confirm-reason-err' : undefined}
            {...form.register('reason')}
          />
          <FieldError id="confirm-reason-err" message={err} />
        </div>
        <p className="text-xs font-semibold text-ink-secondary">Sẽ ghi nhật ký kèm lý do này.</p>
        {error != null && <WriteError error={error} />}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Button type="button" onClick={onClose} disabled={busy}>
            Hủy
          </Button>
          <Button type="submit" variant={danger ? 'danger' : 'primary'} disabled={busy}>
            {busy ? 'Đang lưu…' : confirmLabel}
          </Button>
        </div>
      </form>
    </AdminDialog>
  )
}
