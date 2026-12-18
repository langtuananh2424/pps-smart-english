import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../auth/formErrors'
import { Button } from '../../components/staff'
import { accountSchema } from './AccountEditDialog'
import { AdminDialog, confirmDiscard, FieldError } from './AdminDialog'
import { useRoles, useStaffCreate } from './api'
import { NewPassword } from './PasswordResetDialog'
import { labelCls, TextField } from './staffFields'
import { Loading, RetryError } from './ui'

const schema = accountSchema.extend({ roleCodes: z.array(z.string()).min(1, 'Chọn ít nhất một vai trò') })
type Values = z.infer<typeof schema>

// FR-ADM-04, D-234: tạo tài khoản nhân sự kèm vai trò; mật khẩu do hệ thống sinh, hiện một lần.
export function StaffCreateDialog({ onClose }: { onClose: () => void }) {
  const roles = useRoles()
  const create = useStaffCreate()
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { displayName: '', username: '', email: '', reason: '', roleCodes: [] } })
  const { errors, isDirty } = form.formState
  const [msg, setMsg] = useState('')
  const close = () => confirmDiscard(isDirty) && onClose()

  const submit = form.handleSubmit(async (v) => {
    setMsg('')
    try {
      await create.mutateAsync(v)
    } catch (e) {
      setMsg(applyApiError(e, form.setError, ['displayName', 'username', 'email', 'roleCodes', 'reason']))
    }
  })

  if (create.data) return <NewPassword title="Đã tạo nhân sự" result={{ ...create.data, expiresAt: null }} name={form.getValues('displayName')} onClose={onClose} />
  return (
    <AdminDialog title="Tạo nhân sự" subtitle="Hệ thống tự tạo mật khẩu và hiện cho bạn sau khi lưu." busy={create.isPending} onClose={close} wide>
      <form noValidate onSubmit={submit} className="flex flex-col gap-4">
        <div className="grid gap-4 md:grid-cols-2">
          <TextField id="staff-name" label="Họ tên" reg={form.register('displayName')} error={errors.displayName} placeholder="Nhập họ tên" />
          <TextField id="staff-username" label="Tên đăng nhập" reg={form.register('username')} error={errors.username} placeholder="vd: an.nguyen" />
          <TextField id="staff-email" label="Email (không bắt buộc)" reg={form.register('email')} error={errors.email} placeholder="Nhập email" />
          <TextField id="staff-reason" label="Lý do · Bắt buộc" reg={form.register('reason')} error={errors.reason} placeholder="Nhập lý do để lưu vào nhật ký" />
        </div>
        <fieldset aria-describedby={errors.roleCodes ? 'staff-roles-err' : undefined} className="flex flex-col gap-1.5">
          <legend className={`${labelCls} mb-1.5`}>Vai trò (chọn một hoặc nhiều)</legend>
          {roles.isPending ? (
            <Loading />
          ) : roles.isError ? (
            <RetryError error={roles.error} onRetry={() => roles.refetch()} />
          ) : (
            <div className="grid gap-x-4 rounded-[12px] border border-line p-2 sm:grid-cols-2">
              {roles.data
                .filter((r) => r.code !== 'STUDENT')
                .map((r) => (
                  <label key={r.id} className="flex min-h-11 cursor-pointer items-center gap-3 rounded-[8px] px-2 text-[14px] font-medium text-ink hover:bg-page md:min-h-9">
                    <input type="checkbox" value={r.code} className="size-4 shrink-0 accent-brand-strong" {...form.register('roleCodes')} />
                    {r.name}
                  </label>
                ))}
            </div>
          )}
          <FieldError id="staff-roles-err" message={errors.roleCodes?.message} />
        </fieldset>
        {msg && (
          <p role="alert" className="font-bold text-danger-fg">
            {msg}
          </p>
        )}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Button onClick={close} disabled={create.isPending}>
            Hủy
          </Button>
          <Button type="submit" variant="primary" disabled={create.isPending}>
            {create.isPending ? 'Đang lưu…' : 'Tạo nhân sự'}
          </Button>
        </div>
      </form>
    </AdminDialog>
  )
}
