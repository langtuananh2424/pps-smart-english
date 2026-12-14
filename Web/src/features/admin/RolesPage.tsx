import { ButtonLink, DataTable, PageHeader, staffIcon } from '../../components/staff'
import { useRoles } from './api'
import { Loading, RetryError } from './ui'

// FR-ADM-04: danh sách vai trò.
export function RolesPage() {
  const q = useRoles()
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Vai trò và quyền"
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
            { key: 'perms', header: 'Số quyền', numeric: true, width: 'w-32', render: (r) => r.permissions.length },
            { key: 'members', header: 'Số người', numeric: true, width: 'w-32', render: (r) => r.memberCount },
          ]}
        />
      )}
    </div>
  )
}
