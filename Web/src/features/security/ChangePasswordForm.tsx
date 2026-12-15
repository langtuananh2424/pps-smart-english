import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { z } from 'zod'
import lock from '../../assets/icons/lock.svg'
import { ServerError } from '../../auth/AuthShell'
import { applyApiError } from '../../auth/formErrors'
import { PasswordStrength } from '../../auth/PasswordStrength'
import { passwordSchema } from '../../auth/schemas'
import { TextField } from '../../auth/TextField'
import { ApiError } from '../../lib/api'
import { useChangePassword } from './api'

const schema = z
  .object({
    currentPassword: z.string().min(1, 'Vui lòng nhập mật khẩu hiện tại'),
    newPassword: passwordSchema,
    confirm: z.string(),
  })
  .superRefine((v, ctx) => {
    if (v.newPassword !== v.confirm) ctx.addIssue({ code: 'custom', path: ['confirm'], message: 'Mật khẩu nhập lại không khớp' })
    if (v.newPassword && v.newPassword === v.currentPassword)
      ctx.addIssue({ code: 'custom', path: ['newPassword'], message: 'Mật khẩu mới phải khác mật khẩu hiện tại' })
  })
type Values = z.infer<typeof schema>

export const card = 'flex flex-col gap-4 rounded-[22px] border border-line bg-surface p-4 lg:rounded-lg lg:p-6'
export const btn = 'flex min-h-12 items-center justify-center rounded-sm px-5 text-[15px] font-extrabold disabled:opacity-60'

// HV-ACC-02: đổi mật khẩu khi đang đăng nhập; thành công thì các thiết bị khác bị đăng xuất.
export function ChangePasswordForm() {
  const change = useChangePassword()
  const [serverError, setServerError] = useState('')
  const [noPassword, setNoPassword] = useState(false)
  const [done, setDone] = useState(false)
  const { register, handleSubmit, setError, reset, watch, formState: { errors, isSubmitting } } = useForm<Values>({
    resolver: zodResolver(schema),
  })

  const onSubmit = async (v: Values) => {
    setServerError('')
    setDone(false)
    try {
      await change.mutateAsync({ currentPassword: v.currentPassword, newPassword: v.newPassword })
      reset()
      setDone(true)
    } catch (e) {
      if (e instanceof ApiError && e.code === 'no_password') setNoPassword(true)
      else setServerError(applyApiError(e, setError, ['currentPassword', 'newPassword']))
    }
  }

  if (noPassword)
    return (
      <p role="status" className="rounded-sm bg-subtle p-3 text-[15px] font-semibold text-ink">
        Tài khoản này đăng nhập bằng Google nên chưa có mật khẩu. Để tạo mật khẩu, hãy dùng{' '}
        <Link to="/quen-mat-khau" className="font-extrabold text-brand-strong underline">Quên mật khẩu</Link>.
      </p>
    )

  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-4">
      {done && (
        <p role="status" className="rounded-sm bg-success-bg p-3 text-[15px] font-extrabold text-success-fg">
          Đã đổi mật khẩu. Các thiết bị khác đã được đăng xuất.
        </p>
      )}
      <TextField id="currentPassword" label="Mật khẩu hiện tại" icon={lock} secret autoComplete="current-password"
        error={errors.currentPassword?.message} {...register('currentPassword')} />
      <div className="flex flex-col gap-2">
        <TextField id="newPassword" label="Mật khẩu mới" icon={lock} secret autoComplete="new-password"
          error={errors.newPassword?.message} {...register('newPassword')} />
        <PasswordStrength value={watch('newPassword') ?? ''} />
      </div>
      <TextField id="confirm" label="Nhập lại mật khẩu mới" icon={lock} secret autoComplete="new-password"
        error={errors.confirm?.message} {...register('confirm')} />
      <ServerError text={serverError} />
      <button type="submit" disabled={isSubmitting} className={`${btn} bg-brand text-white shadow-edge-primary lg:self-start`}>
        {isSubmitting ? 'Đang lưu…' : 'Đổi mật khẩu'}
      </button>
    </form>
  )
}
