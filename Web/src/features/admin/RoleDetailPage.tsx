import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useParams } from 'react-router'
import { Button, PageHeader, Status } from '../../components/staff'
import { rbacWrites, useRbacWrite, useRoles, type Role } from './api'
import { PermissionMatrix, toggled } from './PermissionMatrix'
import { ReasonCard } from './staffFields'
import { isLastAdmin, LastAdminBlock, Loading, reasonSchema, RetryError, WriteError } from './ui'

// FR-ADM-04: chi tiết vai trò; chưa có API sửa tên nên chỉ đổi tập quyền.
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
  const [selected, setSelected] = useState(() => new Set(role.permissions))
  const write = useRbacWrite()
  const form = useForm({ resolver: zodResolver(reasonSchema), defaultValues: { reason: '' } })

  const submit = form.handleSubmit(({ reason }) => {
    write.mutate({ reason, call: (r) => rbacWrites.setRolePermissions(role.id, [...selected], r) }, { onSuccess: () => form.reset() })
  })

  if (isLastAdmin(write.error)) return <LastAdminBlock onBack={write.reset} />
  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Vai trò', to: '/quan-tri/vai-tro' }, { label: role.name }]}
        title={role.name}
        status={<span role="status">{write.isSuccess && <Status tone="success">Đã lưu vai trò.</Status>}</span>}
        subtitle={`${role.code} · ${role.memberCount} người · ${role.permissions.length} quyền`}
        actions={
          <Button type="submit" variant="primary" aria-label="Lưu vai trò" disabled={write.isPending}>
            Lưu
          </Button>
        }
      />
      {write.isError && <WriteError error={write.error} onRetry={() => void submit()} />}
      <PermissionMatrix selected={selected} onToggle={(c) => setSelected((s) => toggled(s, c))} />
      <ReasonCard reg={form.register('reason')} error={form.formState.errors.reason} />
    </form>
  )
}
