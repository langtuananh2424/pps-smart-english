import { Link } from 'react-router'
import { DataTable, FilterBar, PageHeader, Pager, SearchInput, Select, useListParams } from '../../components/staff'
import { PAGE_SIZE, useRoles, useStaff } from './api'
import { Loading, RetryError } from './ui'

// FR-ADM-04: danh sách nhân sự; lọc tên/tên đăng nhập/email + vai trò, có số trang (D-223).
export function StaffPage() {
  const f = useListParams({ q: '', role: '' })
  const roles = useRoles()
  const list = useStaff(f.params, f.page)
  const rows = list.data?.data ?? []
  return (
    <div className="flex flex-col gap-4">
      <PageHeader title="Quản lý nhân sự" subtitle="Tìm nhân sự và chỉnh quyền riêng của từng người." />
      <FilterBar>
        <SearchInput aria-label="Tên, tên đăng nhập hoặc email" value={f.text} onChange={(e) => f.setText(e.target.value)} placeholder="Tên, tên đăng nhập hoặc email" className="w-full md:w-[260px]" />
        <Select aria-label="Vai trò" value={f.params.role} onChange={(e) => f.set('role', e.target.value)} className="w-full md:w-48">
          <option value="">Vai trò</option>
          {roles.data?.map((r) => (
            <option key={r.id} value={r.code}>
              {r.name}
            </option>
          ))}
        </Select>
      </FilterBar>
      {list.isPending ? (
        <Loading />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} />
      ) : (
        <DataTable
          caption="Danh sách nhân sự"
          rows={rows}
          rowKey={(u) => u.id}
          twoLine
          empty={<p className="font-semibold text-ink-secondary">Không có nhân sự phù hợp.</p>}
          columns={[
            {
              key: 'name',
              header: 'Nhân sự',
              render: (u) => (
                <span className="min-w-0 break-words">
                  {u.displayName}
                  <span className="block text-xs font-normal text-ink-secondary">@{u.username}{u.email && <> · <span>{u.email}</span></>}</span>
                </span>
              ),
            },
            { key: 'roles', header: 'Vai trò', render: (u) => u.roles.join(', ') },
            {
              key: 'access',
              header: 'Phân quyền',
              width: 'w-32',
              render: (u) => (
                <Link to={`/quan-tri/nhan-su/${u.id}`} aria-label={`Phân quyền ${u.displayName}`} className="font-bold text-brand-strong hover:underline">
                  Phân quyền
                </Link>
              ),
            },
          ]}
        />
      )}
      <Pager page={f.page} size={PAGE_SIZE} total={list.data?.total} busy={list.isPlaceholderData} onPage={f.setPage} />
    </div>
  )
}
