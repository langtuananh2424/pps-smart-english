import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router'
import { Button, Card, PageHeader, staffIcon, Status } from '../../components/staff'
import { rbacWrites, useRbacWrite, useRoles, type Role } from './api'
import { PermissionMatrix, toggled } from './PermissionMatrix'
import { RoleDeleteDialog } from './RoleDeleteDialog'
import { roleNameSchema } from './roleSchema'
import { ReasonCard, TextField } from './staffFields'
import { isLastAdmin, LastAdminBlock, Loading, reasonSchema, RetryError, WriteError } from './ui'

const schema = reasonSchema.extend({ name: roleNameSchema })

// FR-ADM-04, D-222: chi tiết vai trò, sửa tên và tập quyền trong một lần lưu. Mã vai trò không đổi được.
export function RoleDetailPage() {
  const { id } = useParams()
  const q = useRoles()
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  const role = q.data.find((r) => String(r.id) === id)
  if (!role) return <PageHeader title="Không tìm thấy vai trò" subtitle="Vai trò này không tồn tại hoặc đã bị xóa." breadcrumb={[{ label: 'Vai trò', to: '/quan-tri/vai-tro' }]} />
  return <RoleEditor key={role.id} role={role} />
}

function RoleEditor({ role }: { role: Role }) {
  const navigate = useNavigate()
  const [selected, setSelected] = useState(() => new Set(role.permissions))
  const [deleting, setDeleting] = useState(false)
  const write = useRbacWrite()
  const form = useForm({ resolver: zodResolver(schema), defaultValues: { name: role.name, reason: '' } })
  const { errors } = form.formState

  const submit = form.handleSubmit(({ name, reason }) => {
    write.mutate({ reason, call: (r) => rbacWrites.updateRole(role.id, { name, permissions: [...selected] }, r) }, { onSuccess: () => form.reset({ name, reason: '' }) })
  })

  if (isLastAdmin(write.error)) return <LastAdminBlock onBack={write.reset} />
  return (
    <>
      <form onSubmit={submit} noValidate className="flex flex-col gap-4">
        <PageHeader
          breadcrumb={[{ label: 'Vai trò', to: '/quan-tri/vai-tro' }, { label: role.name }]}
          title={role.name}
          status={<span role="status">{write.isSuccess && <Status tone="success">Đã lưu vai trò.</Status>}</span>}
          subtitle={`${role.code} · ${role.memberCount} người · ${role.permissions.length} quyền`}
          actions={
            <>
              <Button variant="danger" icon={staffIcon.delete} onClick={() => setDeleting(true)}>
                Xóa vai trò
              </Button>
              <Button type="submit" variant="primary" aria-label="Lưu vai trò" disabled={write.isPending}>
                Lưu
              </Button>
            </>
          }
        />
        {write.isError && <WriteError error={write.error} onRetry={() => void submit()} />}
        <div className="grid gap-4 lg:grid-cols-2">
          <Card title="Thông tin vai trò">
            <TextField id="name" label="Tên vai trò" reg={form.register('name')} error={errors.name} />
          </Card>
          <ReasonCard reg={form.register('reason')} error={errors.reason} />
        </div>
        <PermissionMatrix selected={selected} onToggle={(c) => setSelected((s) => toggled(s, c))} />
      </form>
      {deleting && <RoleDeleteDialog role={role} onClose={() => setDeleting(false)} onDeleted={() => void navigate('/quan-tri/vai-tro', { replace: true, state: { deletedRole: role.name } })} />}
    </>
  )
}
