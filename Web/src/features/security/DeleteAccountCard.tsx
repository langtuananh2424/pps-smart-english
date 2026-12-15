import { useState } from 'react'
import { useForm } from 'react-hook-form'
import lock from '../../assets/icons/lock.svg'
import user from '../../assets/icons/user.svg'
import { useAuth } from '../../auth/AuthContext'
import { ServerError } from '../../auth/AuthShell'
import { applyApiError } from '../../auth/formErrors'
import { TextField } from '../../auth/TextField'
import { Modal } from '../practice/Modal'
import { pillNeutral } from '../practice/questions/ui'
import { useMe } from '../profile/api'
import { useDeleteAccount } from './api'
import { btn, card } from './ChangePasswordForm'

type Values = { confirmIdentifier: string; password: string }

export const DELETED_NOTICE = 'Tài khoản của bạn đã được xóa. Bạn có thể đăng ký lại bằng tên đăng nhập hoặc email này như một tài khoản mới.'

function ConfirmDialog({ username, hasPassword, onClose }: { username: string; hasPassword: boolean; onClose: () => void }) {
  const { logout } = useAuth()
  const del = useDeleteAccount()
  const [serverError, setServerError] = useState('')
  const { register, handleSubmit, setError, watch, formState: { errors } } = useForm<Values>({
    defaultValues: { confirmIdentifier: '', password: '' },
  })
  const typed = watch('confirmIdentifier').trim().toLowerCase() === username.toLowerCase()

  const onSubmit = async (v: Values) => {
    setServerError('')
    try {
      await del.mutateAsync({ confirmIdentifier: v.confirmIdentifier.trim(), password: hasPassword ? v.password : undefined })
    } catch (e) {
      setServerError(applyApiError(e, setError, ['confirmIdentifier', 'password']))
      return
    }
    await logout(DELETED_NOTICE) // server đã thu hồi mọi phiên; dọn phiên phía client và về trang đăng nhập
  }

  return (
    <Modal title="Xóa tài khoản?" locked={del.isPending} onClose={onClose}>
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="mt-3 flex flex-col gap-4">
        <ul className="list-disc space-y-1 pl-5 text-[15px] font-semibold text-ink-secondary">
          <li>Bạn bị đăng xuất khỏi mọi thiết bị và không đăng nhập lại tài khoản này được nữa.</li>
          <li>Bạn mất quyền vào các khóa đã mua, lớp đang học và lượt chấm AI còn lại.</li>
          <li>Đăng ký lại bằng tên đăng nhập hoặc email này sẽ là tài khoản mới, không có tiến độ cũ.</li>
        </ul>
        <TextField id="confirmIdentifier" label={`Nhập tên đăng nhập ${username} để xác nhận`} icon={user} autoComplete="off"
          autoCapitalize="none" spellCheck={false} data-autofocus error={errors.confirmIdentifier?.message} {...register('confirmIdentifier')} />
        {hasPassword && (
          <TextField id="deletePassword" label="Mật khẩu" icon={lock} secret autoComplete="current-password"
            error={errors.password?.message} {...register('password')} />
        )}
        <ServerError text={serverError} />
        <div className="flex justify-end gap-3">
          <button type="button" disabled={del.isPending} onClick={onClose} className={pillNeutral}>Hủy</button>
          <button type="submit" disabled={del.isPending || !typed} className={`${btn} bg-danger text-white`}>
            {del.isPending ? 'Đang xóa…' : 'Xóa tài khoản'}
          </button>
        </div>
      </form>
    </Modal>
  )
}

// Học viên tự xóa tài khoản (soft delete): có hộp xác nhận gõ lại tên đăng nhập và mật khẩu.
export function DeleteAccountCard() {
  const me = useMe()
  const [open, setOpen] = useState(false)
  return (
    <section aria-labelledby="delete-account-title" className={card}>
      <div>
        <h2 id="delete-account-title" className="text-xl font-black text-ink">Xóa tài khoản</h2>
        <p className="text-sm font-semibold text-ink-secondary">
          Xóa tài khoản sẽ đăng xuất bạn khỏi mọi thiết bị và bạn mất quyền vào các khóa đã mua. Bạn không tự khôi phục được.
        </p>
      </div>
      <button type="button" disabled={!me.data} onClick={() => setOpen(true)}
        className={`${btn} border border-line bg-surface text-danger lg:self-start`}>
        Xóa tài khoản
      </button>
      {open && me.data && (
        <ConfirmDialog username={me.data.username} hasPassword={me.data.hasPassword !== false} onClose={() => setOpen(false)} />
      )}
    </section>
  )
}
