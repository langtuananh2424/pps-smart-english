import type { FieldError, UseFormRegisterReturn } from 'react-hook-form'
import { Button, Card, Field, labelClass } from '../../components/staff'

// Ô nhập có nhãn 12px phía trên, dùng chung cho các form khu nhân sự.
export const labelCls = labelClass

interface TextFieldProps {
  id: string
  label: string
  reg: UseFormRegisterReturn
  error?: FieldError
  placeholder?: string
}

export function TextField({ id, label, reg, error, placeholder }: TextFieldProps) {
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className={labelCls}>
        {label}
      </label>
      <Field id={id} placeholder={placeholder} aria-invalid={!!error} aria-describedby={error ? `${id}-err` : undefined} {...reg} />
      {error && (
        <p id={`${id}-err`} role="alert" className="text-xs font-bold text-danger-fg">
          {error.message}
        </p>
      )}
    </div>
  )
}

// Khối "Nhật ký" của mọi form ghi RBAC: lý do bắt buộc.
export const ReasonCard = ({ reg, error }: { reg: UseFormRegisterReturn; error?: FieldError }) => (
  <Card title="Nhật ký">
    <TextField id="reason" label="Lý do · Bắt buộc" reg={reg} error={error} placeholder="Nhập lý do thay đổi" />
    <p className="mt-2 text-xs text-ink-muted">Sẽ ghi nhật ký.</p>
  </Card>
)

export const LoadMoreButton = ({ onClick, busy }: { onClick: () => void; busy: boolean }) => (
  <Button variant="secondary" onClick={onClick} disabled={busy} className="self-start">
    {busy ? 'Đang tải...' : 'Tải thêm'}
  </Button>
)
