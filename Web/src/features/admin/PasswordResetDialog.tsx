import { useState } from 'react'
import { Button } from '../../components/staff'
import { AdminDialog } from './AdminDialog'
import { useAccountPasswordReset, type Account, type PasswordResetResult } from './accountsApi'
import { ReasonConfirmDialog } from './ReasonConfirmDialog'

const day = (v: string) => new Date(v).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' })

// Mật khẩu hệ thống vừa sinh, dùng chung cho đặt lại mật khẩu và tạo nhân sự.
export function NewPassword({ title, result, name, onClose }: { title: string; result: PasswordResetResult; name: string; onClose: () => void }) {
  const [copy, setCopy] = useState<'idle' | 'done' | 'failed'>('idle')
  const copyAll = () =>
    navigator.clipboard.writeText(`Tên đăng nhập: ${result.username}\nMật khẩu: ${result.password}`).then(
      () => setCopy('done'),
      () => setCopy('failed'),
    )
  return (
    <AdminDialog title={title} subtitle={name} onClose={onClose}>
      <dl className="grid grid-cols-[auto_minmax(0,1fr)] items-baseline gap-x-4 gap-y-2 rounded-[8px] bg-reward-bg p-4 text-reward-fg">
        <dt className="text-[13px] font-semibold">Tên đăng nhập</dt>
        <dd className="break-all font-mono text-[16px] font-bold">{result.username}</dd>
        <dt className="text-[13px] font-semibold">Mật khẩu</dt>
        <dd className="select-all break-all font-mono text-[20px] font-bold tracking-wider">{result.password}</dd>
      </dl>
      <p className="text-[14px] font-semibold text-ink">
        Mật khẩu chỉ hiện một lần này, hãy chép lại trước khi đóng.{' '}
        {result.expiresAt
          ? `Dùng được đến ${day(result.expiresAt)}; lần đăng nhập tới người này phải tự đặt mật khẩu mới.`
          : 'Nhắc người này đổi mật khẩu ở màn Bảo mật sau khi đăng nhập.'}
      </p>
      {copy !== 'idle' && (
        <p role="status" className={`text-[13px] font-bold ${copy === 'done' ? 'text-success-fg' : 'text-danger-fg'}`}>
          {copy === 'done' ? 'Đã sao chép.' : 'Không sao chép được, hãy bôi đen và chép tay.'}
        </p>
      )}
      <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <Button onClick={onClose}>Đóng</Button>
        <Button variant="primary" onClick={() => void copyAll()}>
          Sao chép
        </Button>
      </div>
    </AdminDialog>
  )
}

// FR-ADM-07: admin đặt lại mật khẩu và nhận mật khẩu mới để giao cho chủ tài khoản. Khác "Quên mật khẩu" (người dùng tự làm qua email).
export function PasswordResetDialog({ account, onClose }: { account: Account; onClose: () => void }) {
  const reset = useAccountPasswordReset(account.id)
  const name = account.displayName || account.username
  if (reset.data) return <NewPassword title="Đã đặt lại mật khẩu" result={reset.data} name={name} onClose={onClose} />
  return (
    <ReasonConfirmDialog
      title={`Đặt lại mật khẩu của ${name}?`}
      subtitle={`@${account.username}`}
      consequence="Hệ thống tạo mật khẩu mới và hiện cho bạn để giao lại. Mật khẩu cũ không dùng được nữa và người này bị đăng xuất khỏi mọi thiết bị."
      confirmLabel="Đặt lại mật khẩu"
      busy={reset.isPending}
      error={reset.error}
      onConfirm={(reason) => reset.mutate(reason)}
      onClose={onClose}
    />
  )
}
