import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { applyApiError } from '../../auth/formErrors'
import { Button } from '../../components/staff'
import { AdminDialog, confirmDiscard } from './AdminDialog'
import { rbacWrites, useRbacWrite, type Role } from './api'
import { PermissionMatrix, toggled } from './PermissionMatrix'
import { TextField } from './staffFields'
import { isLastAdmin, LastAdminBlock, reasonSchema } from './ui'

const editSchema = reasonSchema.extend({
  code: z.string(),
  name: z.string().trim().min(1, 'Vui lòng nhập tên vai trò').max(100, 'Tên tối đa 100 ký tự'),
})
const createSchema = editSchema.extend({ code: z.string().regex(/^[A-Z][A-Z_]{1,49}$/, 'Mã dạng IN_HOA_GACH_DUOI, 2 đến 50 ký tự') })
type Values = z.infer<typeof editSchema>

const sameSet = (a: Set<string>, b: string[]) => a.size === b.length && b.every((x) => a.has(x))

// FR-ADM-04, D-222: tạo vai trò (không truyền role) hoặc sửa tên và quyền trong một lần lưu. Mã vai trò chỉ đặt lúc tạo.
export function RoleFormDialog({ role, onClose, onSaved }: { role?: Role; onClose: () => void; onSaved: (name: string) => void }) {
  const before = role?.permissions ?? []
  const [selected, setSelected] = useState(() => new Set(before))
  const [msg, setMsg] = useState('')
  const write = useRbacWrite<Role>()
  const form = useForm<Values>({ resolver: zodResolver(role ? editSchema : createSchema), defaultValues: { code: role?.code ?? '', name: role?.name ?? '', reason: '' } })
  const { errors, isDirty } = form.formState
  const permsChanged = !sameSet(selected, before)
  const close = () => confirmDiscard(isDirty || permsChanged) && onClose()

  const submit = form.handleSubmit(async ({ code, name, reason }) => {
    setMsg('')
    if (role && name === role.name && !permsChanged) {
      setMsg('Bạn chưa thay đổi thông tin nào.')
      return
    }
    const permissions = [...selected]
    try {
      await write.mutateAsync({
        reason,
        call: (r) => (role ? rbacWrites.updateRole(role.id, { name, permissions }, r) : rbacWrites.createRole({ code, name, permissions }, r)),
      })
      onSaved(name)
    } catch (e) {
      if (!isLastAdmin(e)) setMsg(applyApiError(e, form.setError, ['code', 'name']))
    }
  })

  return (
    <AdminDialog
      title={role ? `Sửa vai trò “${role.name}”` : 'Tạo vai trò'}
      subtitle={role ? `${role.code} · ${role.memberCount} người đang mang vai trò này` : 'Đặt mã, tên rồi chọn các quyền.'}
      busy={write.isPending}
      onClose={close}
      large
    >
      {isLastAdmin(write.error) ? (
        <LastAdminBlock onBack={write.reset} />
      ) : (
        <form noValidate onSubmit={submit} className="flex flex-col gap-4">
          <div className={`grid gap-4 md:grid-cols-2 ${role ? '' : 'lg:grid-cols-3'}`}>
            {!role && <TextField id="code" label="Mã vai trò" reg={form.register('code')} error={errors.code} placeholder="VD: SUPPORT_LEAD" />}
            <TextField id="name" label="Tên vai trò" reg={form.register('name')} error={errors.name} placeholder="Nhập tên vai trò" />
            <div className={role ? '' : 'md:col-span-2 lg:col-span-1'}>
              <TextField id="reason" label="Lý do · Bắt buộc" reg={form.register('reason')} error={errors.reason} placeholder="Nhập lý do để lưu vào nhật ký" />
            </div>
          </div>
          <PermissionMatrix selected={selected} onToggle={(c) => setSelected((s) => toggled(s, c))} />
          {msg && (
            <p role="alert" className="font-bold text-danger-fg">
              {msg}
            </p>
          )}
          <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
            <Button onClick={close} disabled={write.isPending}>
              Hủy
            </Button>
            <Button type="submit" variant="primary" disabled={write.isPending}>
              {write.isPending ? 'Đang lưu…' : role ? 'Lưu thay đổi' : 'Tạo vai trò'}
            </Button>
          </div>
        </form>
      )}
    </AdminDialog>
  )
}
