import { useState } from 'react'
import { DataTable, Pager, Status } from '../../components/staff'
import { useAccounts } from './accountsApi'
import { AdminDialog } from './AdminDialog'
import type { Role } from './api'
import { Loading, RetryError } from './ui'

// FR-ADM-04: ai đang mang vai trò. Dùng chung API danh sách tài khoản nên số dòng khớp cột Số người (gồm cả tài khoản khóa, đã xóa).
export function RoleMembersDialog({ role, onClose }: { role: Role; onClose: () => void }) {
  const [page, setPage] = useState(1)
  const list = useAccounts({ q: '', role: role.code, status: '' }, page)
  return (
    <AdminDialog title={`Người mang vai trò “${role.name}”`} onClose={onClose} wide>
      {list.isPending ? (
        <Loading />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} />
      ) : (
        <div className="max-h-[55vh] overflow-y-auto">
          <DataTable
            caption={`Người mang vai trò ${role.name}`}
            rows={list.data.data}
            rowKey={(a) => a.id}
            empty={<p className="text-[14px] text-ink-secondary">Không còn ai mang vai trò này.</p>}
            columns={[
              { key: 'username', header: 'Tên tài khoản', render: (a) => <span className="font-bold">{a.username}</span> },
              {
                key: 'name',
                header: 'Họ tên',
                render: (a) => (
                  <span className="inline-flex flex-wrap items-center gap-2">
                    {a.displayName || <span className="text-ink-muted">Chưa có tên</span>}
                    {a.status !== 'ACTIVE' && <Status tone={a.status === 'LOCKED' ? 'danger' : 'neutral'}>{a.status === 'LOCKED' ? 'Đã khóa' : 'Đã xóa'}</Status>}
                  </span>
                ),
              },
            ]}
          />
        </div>
      )}
      <Pager page={page} total={list.data?.total} busy={list.isPlaceholderData} onPage={setPage} />
    </AdminDialog>
  )
}
