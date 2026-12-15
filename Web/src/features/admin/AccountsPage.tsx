import { useState } from 'react'
import { useAuth } from '../../auth/AuthContext'
import { ButtonLink, DataTable, FilterBar, PageHeader, SearchInput, Select, Status } from '../../components/staff'
import { EmptyState, ErrorState, LoadingState } from '../../components/states'
import { useRoles } from './api'
import { useAccounts, type Account } from './accountsApi'
import { LoadMoreButton } from './staffFields'
import { useDebounced } from './useDebounced'

const STATUS = { ACTIVE: 'Hoạt động', LOCKED: 'Đã khóa', DELETED: 'Đã xóa' }
const TONE = { ACTIVE: 'success', LOCKED: 'danger', DELETED: 'neutral' } as const

// FR-ADM-07: danh sách tài khoản học viên và nhân sự, lọc tên/tên đăng nhập/email, vai trò, trạng thái.
export function AccountsPage() {
  const { user } = useAuth()
  const [q, setQ] = useState('')
  const [role, setRole] = useState('')
  const [status, setStatus] = useState('')
  const roles = useRoles() // 403 với người không có rbac.manage: ô lọc vai trò chỉ còn nhãn
  const list = useAccounts({ q: useDebounced(q.trim()), role, status })
  const rows = list.data?.pages.flatMap((p) => p.data) ?? []
  return (
    <div className="flex flex-col gap-4">
      <PageHeader title="Quản lý tài khoản" subtitle="Khóa hoặc mở khóa tài khoản học viên và nhân sự." />
      <FilterBar>
        <SearchInput aria-label="Tên, tên đăng nhập hoặc email" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Tên, tên đăng nhập hoặc email" className="w-full md:w-[260px]" />
        <Select aria-label="Vai trò" value={role} onChange={(e) => setRole(e.target.value)} className="w-full md:w-48">
          <option value="">Vai trò</option>
          {roles.data?.map((r) => (
            <option key={r.id} value={r.code}>
              {r.name}
            </option>
          ))}
        </Select>
        <Select aria-label="Trạng thái" value={status} onChange={(e) => setStatus(e.target.value)} className="w-full md:w-44">
          <option value="">Trạng thái</option>
          <option value="ACTIVE">{STATUS.ACTIVE}</option>
          <option value="LOCKED">{STATUS.LOCKED}</option>
          <option value="DELETED">{STATUS.DELETED}</option>
        </Select>
      </FilterBar>
      {list.isPending ? (
        <LoadingState />
      ) : list.isError ? (
        <ErrorState onRetry={() => list.refetch()} />
      ) : (
        <DataTable
          caption="Danh sách tài khoản"
          rows={rows}
          rowKey={(a) => a.id}
          twoLine
          empty={<EmptyState title="Không có tài khoản phù hợp" hint="Thử đổi từ khóa hoặc bộ lọc." />}
          columns={[
            {
              key: 'name',
              header: 'Tài khoản',
              render: (a) => (
                <span className="min-w-0">
                  <span className="block truncate">{a.displayName || a.username}</span>
                  <span title={a.email ?? a.username} className="block truncate text-xs font-normal text-ink-secondary">
                    @{a.username}{a.email && <> · <span>{a.email}</span></>}
                  </span>
                </span>
              ),
            },
            { key: 'roles', header: 'Vai trò', render: (a) => a.roles.join(', ') },
            {
              key: 'status',
              header: 'Trạng thái',
              width: 'w-36',
              render: (a) => <Status tone={TONE[a.status]}>{STATUS[a.status]}</Status>,
            },
            // Không khóa chính mình: backend cũng chặn (409 self_lock).
            { key: 'action', header: 'Thao tác', width: 'w-28', render: (a) => (a.id === user?.id || a.status === 'DELETED' ? null : <LockLink a={a} />) },
          ]}
        />
      )}
      {list.hasNextPage && <LoadMoreButton onClick={() => list.fetchNextPage()} busy={list.isFetchingNextPage} />}
    </div>
  )
}

function LockLink({ a }: { a: Account }) {
  const locked = a.status === 'LOCKED'
  return (
    <ButtonLink
      to={`/quan-tri/tai-khoan/${a.id}/${locked ? 'mo-khoa' : 'khoa'}`}
      state={{ account: a }}
      variant={locked ? 'secondary' : 'danger'}
      aria-label={`${locked ? 'Mở khóa' : 'Khóa'} ${a.displayName || a.username}`}
    >
      {locked ? 'Mở khóa' : 'Khóa'}
    </ButtonLink>
  )
}
