import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { ButtonLink, DataTable, PageHeader, staffIcon, Status } from '../../components/staff'
import { useRoles, type Role } from './api'
import { RoleDeleteDialog } from './RoleDeleteDialog'
import { Loading, RetryError } from './ui'

// FR-ADM-04, D-222: danh sách vai trò; sửa và xóa ở menu ⋯ cuối dòng.
export function RolesPage() {
  const q = useRoles()
  const navigate = useNavigate()
  const [deleting, setDeleting] = useState<Role | null>(null)
  // Xóa ở trang chi tiết thì tên vai trò vừa xóa đi kèm khi chuyển về đây.
  const fromDetail = (useLocation().state as { deletedRole?: string } | null)?.deletedRole
  const [deleted, setDeleted] = useState(fromDetail)
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Vai trò và quyền"
        status={<span role="status">{deleted && <Status tone="success">Đã xóa vai trò “{deleted}”.</Status>}</span>}
        subtitle={q.data && `${q.data.length} vai trò`}
        actions={
          <ButtonLink to="/quan-tri/vai-tro/moi" variant="primary" icon={staffIcon.plus}>
            Tạo vai trò
          </ButtonLink>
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
          rowHref={(r) => `/quan-tri/vai-tro/${r.id}`}
          rowMenuLabel={(r) => `Thao tác ${r.name}`}
          rowMenu={(r) => [
            { label: 'Sửa tên và quyền', icon: staffIcon.edit, onSelect: () => navigate(`/quan-tri/vai-tro/${r.id}`) },
            { label: 'Xóa vai trò', icon: staffIcon.delete, danger: true, onSelect: () => setDeleting(r) },
          ]}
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
            { key: 'perms', header: 'Số quyền', numeric: true, width: 'w-32', render: (r) => r.permissions.length },
            { key: 'members', header: 'Số người', numeric: true, width: 'w-32', render: (r) => r.memberCount },
          ]}
        />
      )}
      {deleting && (
        <RoleDeleteDialog
          role={deleting}
          onClose={() => setDeleting(null)}
          onDeleted={() => {
            setDeleted(deleting.name)
            setDeleting(null)
          }}
        />
      )}
    </div>
  )
}
