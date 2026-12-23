import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../auth/formErrors'
import { usernameSchema } from '../../auth/schemas'
import { Button } from '../../components/staff'
import { LoadingState } from '../../components/states'
import { AdminDialog, confirmDiscard } from './AdminDialog'
import { useAccountDetail, useAccountUpdate, type Account, type AccountPatch } from './accountsApi'
import { TextField } from './staffFields'
import { reasonSchema, RetryError } from './ui'

export const accountSchema = reasonSchema.extend({
  displayName: z.string().trim().min(1, 'Vui lòng nhập họ tên').max(100, 'Họ tên tối đa 100 ký tự'),
  username: usernameSchema,
  email: z
    .string()
    .trim()
    .toLowerCase()
    .refine((v) => v === '' || z.string().email().safeParse(v).success, 'Email không hợp lệ'),
})
type Values = z.infer<typeof accountSchema>
const FIELDS = ['displayName', 'username', 'email', 'reason'] as const

// FR-ADM-07: sửa họ tên, tên đăng nhập, email. Vai trò sửa ở hộp thoại Phân quyền.
export function AccountEditDialog({ account, onClose, onSaved }: { account: Pick<Account, 'id' | 'username'>; onClose: () => void; onSaved: (name: string) => void }) {
  const detail = useAccountDetail(account.id)
  if (detail.data) return <AccountEditForm account={detail.data} onClose={onClose} onSaved={onSaved} />
  return (
    <AdminDialog title="Sửa thông tin tài khoản" subtitle={`@${account.username}`} onClose={onClose}>
      {detail.isError ? <RetryError error={detail.error} onRetry={() => detail.refetch()} /> : <LoadingState />}
    </AdminDialog>
  )
}

function AccountEditForm({ account, onClose, onSaved }: { account: Account; onClose: () => void; onSaved: (name: string) => void }) {
  const before = { displayName: account.displayName ?? '', username: account.username, email: account.email ?? '' }
  const form = useForm<Values>({ resolver: zodResolver(accountSchema), defaultValues: { ...before, reason: '' } })
  const { errors, isDirty } = form.formState
  const write = useAccountUpdate(account.id)
  const [msg, setMsg] = useState('')
  const emailChanged = form.watch('email').trim().toLowerCase() !== before.email

  const submit = form.handleSubmit(async (v) => {
    setMsg('')
    const body: AccountPatch = { reason: v.reason }
    for (const k of ['displayName', 'username', 'email'] as const) if (v[k] !== before[k]) body[k] = v[k]
    if (Object.keys(body).length === 1) {
      setMsg('Bạn chưa thay đổi thông tin nào.')
      return
    }
    try {
      await write.mutateAsync(body)
      onSaved(v.displayName)
    } catch (e) {
      setMsg(applyApiError(e, form.setError, FIELDS))
    }
  })

  return (
    <AdminDialog title="Sửa thông tin tài khoản" subtitle={`@${account.username}`} busy={write.isPending} onClose={() => confirmDiscard(isDirty) && onClose()}>
      <form noValidate onSubmit={submit} className="flex flex-col gap-4">
        <TextField id="acc-name" label="Họ tên" reg={form.register('displayName')} error={errors.displayName} placeholder="Nhập họ tên" />
        <TextField id="acc-username" label="Tên đăng nhập" reg={form.register('username')} error={errors.username} placeholder="vd: an.nguyen" />
        <TextField id="acc-email" label="Email (không bắt buộc)" reg={form.register('email')} error={errors.email} placeholder="Nhập email" />
        {emailChanged && (
          <p className="rounded-[8px] bg-subtle p-3 text-[13px] font-semibold text-ink">
            Đổi email thì người này bị đăng xuất khỏi mọi thiết bị và phải xác thực email mới.
          </p>
        )}
        <TextField id="acc-reason" label="Lý do · Bắt buộc" reg={form.register('reason')} error={errors.reason} placeholder="Nhập lý do để lưu vào nhật ký" />
        {msg && (
          <p role="alert" className="font-bold text-danger-fg">
            {msg}
          </p>
        )}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Button onClick={() => confirmDiscard(isDirty) && onClose()} disabled={write.isPending}>
            Hủy
          </Button>
          <Button type="submit" variant="primary" disabled={write.isPending}>
            {write.isPending ? 'Đang lưu…' : 'Lưu thay đổi'}
          </Button>
        </div>
      </form>
    </AdminDialog>
  )
}
