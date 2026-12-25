import type { ReactNode } from 'react'
import { Button } from '../../../components/staff'
import { AdminDialog } from '../AdminDialog'
import { WriteError } from '../ui'

// Hỏi lại trước thao tác không hoàn tác được; API đầu vào không nhận lý do.
export function ConfirmDialog({ title, subtitle, children, confirmLabel, busy, error, onConfirm, onClose }: {
  title: string
  subtitle?: ReactNode
  children: ReactNode
  confirmLabel: string
  busy: boolean
  error: unknown
  onConfirm: () => void
  onClose: () => void
}) {
  return (
    <AdminDialog title={title} subtitle={subtitle} onClose={onClose} busy={busy}>
      <div className="rounded-[8px] bg-danger-bg p-3 text-[13px] font-semibold text-danger-fg">{children}</div>
      {error != null && <WriteError error={error} />}
      <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <Button onClick={onClose} disabled={busy}>
          Đóng
        </Button>
        <Button variant="danger" onClick={onConfirm} disabled={busy}>
          {confirmLabel}
        </Button>
      </div>
    </AdminDialog>
  )
}
