import { useState } from 'react'
import { Icon } from '../../components/Icon'
import { Button, DataTable, IconAction, PageHeader, staffIcon, Status } from '../../components/staff'
import { useRoles, type Role } from './api'
import { RoleDeleteDialog } from './RoleDeleteDialog'
import { RoleFormDialog } from './RoleFormDialog'
import { RoleInfoDialog } from './RoleInfoDialog'
import { RoleMembersDialog } from './RoleMembersDialog'
import { Loading, RetryError } from './ui'

// FR-ADM-04, D-222: danh sách vai trò; bấm tên để xem, sửa và xóa bằng nút icon ở cột Thao tác.
export function RolesPage() {
  const q = useRoles()
  const [deleting, setDeleting] = useState<Role | null>(null)
  const [viewing, setViewing] = useState<Role | null>(null)
  const [members, setMembers] = useState<Role | null>(null)
  const [form, setForm] = useState<{ role?: Role } | null>(null) // không có role = tạo mới
  const [notice, setNotice] = useState('')
  const openForm = (role?: Role) => {
    setNotice('')
    setForm({ role })
  }
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Vai trò và quyền"
        status={<span role="status">{notice && <Status tone="success">{notice}</Status>}</span>}
        subtitle={q.data && `${q.data.length} vai trò`}
        actions={
          <Button variant="primary" icon={staffIcon.plus} onClick={() => openForm()}>
            Tạo vai trò
          </Button>
        }
      />
      {q.isPending ? (
        <Loading />
      ) : q.isError ? (
        <RetryError error={q.error} onRetry={() => q.refetch()} />
      ) : (
        <DataTable
          caption="Danh sách vai trò"
          rows={q.data}
          rowKey={(r) => r.id}
          onRowOpen={setViewing}
          columns={[
            {
              key: 'name',
              header: 'Vai trò',
              render: (r) => (
                <>
                  {r.name} <span className="font-normal text-ink-muted">({r.code})</span>
                </>
              ),
            },
            { key: 'kind', header: 'Loại', width: 'w-32', render: (r) => (r.builtIn ? 'Mặc định' : 'Tự tạo') },
            { key: 'perms', header: 'Số quyền', numeric: true, center: true, width: 'w-32', render: (r) => r.permissions.length },
            {
              key: 'members',
              header: 'Số người',
              numeric: true,
              center: true,
              width: 'w-32',
              render: (r) =>
                r.memberCount > 0 ? (
                  <button
                    type="button"
                    title="Xem danh sách người"
                    aria-label={`Xem ${r.memberCount} người mang vai trò ${r.name}`}
                    onClick={() => setMembers(r)}
                    className="relative z-10 inline-flex min-h-11 min-w-11 items-center justify-center gap-1.5 rounded-[8px] px-2 font-bold text-brand-strong underline underline-offset-2 hover:bg-subtle focus-visible:outline-2 focus-visible:outline-brand md:min-h-8"
                  >
                    <Icon src={staffIcon.user} size={16} />
                    {r.memberCount}
                  </button>
                ) : (
                  <span className="inline-flex items-center gap-1.5 px-2 text-ink-muted">
                    <Icon src={staffIcon.user} size={16} />0
                  </span>
                ),
            },
            {
              key: 'action',
              header: 'Thao tác',
              width: 'md:w-32',
              render: (r) => (
                <span className="relative z-10 flex flex-wrap items-center justify-end gap-2 md:justify-start">
                  <IconAction icon={staffIcon.edit} label="Sửa tên và quyền" aria-label={`Sửa tên và quyền ${r.name}`} onClick={() => openForm(r)} />
                  <IconAction icon={staffIcon.delete} label="Xóa vai trò" aria-label={`Xóa vai trò ${r.name}`} variant="danger" onClick={() => setDeleting(r)} />
                </span>
              ),
            },
          ]}
        />
      )}
      {form && (
        <RoleFormDialog
          role={form.role}
          onClose={() => setForm(null)}
          onSaved={(name) => {
            setNotice(form.role ? `Đã lưu vai trò “${name}”.` : `Đã tạo vai trò “${name}”.`)
            setForm(null)
          }}
        />
      )}
      {viewing && <RoleInfoDialog role={viewing} onClose={() => setViewing(null)} />}
      {members && <RoleMembersDialog role={members} onClose={() => setMembers(null)} />}
      {deleting && (
        <RoleDeleteDialog
          role={deleting}
          onClose={() => setDeleting(null)}
          onDeleted={() => {
            setNotice(`Đã xóa vai trò “${deleting.name}”.`)
            setDeleting(null)
          }}
        />
      )}
    </div>
  )
}
