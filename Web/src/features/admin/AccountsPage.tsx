import { useState } from 'react'
import { Link } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { EmptyState, ErrorState, LoadingState } from '../../components/states'
import { useRoles } from './api'
import { useAccounts, type Account } from './accountsApi'
import { useDebounced } from './useDebounced'
import { inputCls, labelCls, LoadMore, PageHead, Section } from './ui'

const STATUS = { ACTIVE: 'Hoạt động', LOCKED: 'Đã khóa' }

// FR-ADM-07 (Figma 482:16497): danh sách tài khoản học viên và nhân sự, lọc tên/email, vai trò, trạng thái.
export function AccountsPage() {
  const { user } = useAuth()
  const [q, setQ] = useState('')
  const [role, setRole] = useState('')
  const [status, setStatus] = useState('')
  const roles = useRoles() // 403 với người không có rbac.manage: ô lọc vai trò chỉ còn "Tất cả"
  const list = useAccounts({ q: useDebounced(q.trim()), role, status })
  const rows = list.data?.pages.flatMap((p) => p.data) ?? []
  return (
    <>
      <PageHead title="Quản lý tài khoản" sub="Khóa hoặc mở khóa tài khoản học viên và nhân sự." />
      <Section title="Bộ lọc">
        <div className="grid gap-3 md:grid-cols-3">
          <div className="flex flex-col gap-2">
            <label htmlFor="q" className={labelCls}>
              Tên hoặc email
            </label>
            <input id="q" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Nhập để tìm" className={inputCls} />
          </div>
          <div className="flex flex-col gap-2">
            <label htmlFor="role" className={labelCls}>
              Vai trò
            </label>
            <select id="role" value={role} onChange={(e) => setRole(e.target.value)} className={inputCls}>
              <option value="">Tất cả vai trò</option>
              {roles.data?.map((r) => (
                <option key={r.id} value={r.code}>
                  {r.name}
                </option>
              ))}
            </select>
          </div>
          <div className="flex flex-col gap-2">
            <label htmlFor="status" className={labelCls}>
              Trạng thái
            </label>
            <select id="status" value={status} onChange={(e) => setStatus(e.target.value)} className={inputCls}>
              <option value="">Tất cả trạng thái</option>
              <option value="ACTIVE">{STATUS.ACTIVE}</option>
              <option value="LOCKED">{STATUS.LOCKED}</option>
            </select>
          </div>
        </div>
      </Section>
      <Section title="Tài khoản">
        {list.isPending ? (
          <LoadingState />
        ) : list.isError ? (
          <ErrorState onRetry={() => list.refetch()} />
        ) : rows.length === 0 ? (
          <EmptyState title="Không có tài khoản phù hợp" hint="Thử đổi từ khóa hoặc bộ lọc." />
        ) : (
          <ul>
            {rows.map((a) => (
              <AccountRow key={a.id} a={a} self={a.id === user?.id} />
            ))}
          </ul>
        )}
      </Section>
      {list.hasNextPage && <LoadMore onClick={() => list.fetchNextPage()} busy={list.isFetchingNextPage} />}
    </>
  )
}

function AccountRow({ a, self }: { a: Account; self: boolean }) {
  const locked = a.status === 'LOCKED'
  const name = a.displayName || a.email
  return (
    <li className="grid gap-1 border-b border-line-brand p-2.5 last:border-b-0 md:grid-cols-4 md:items-center md:gap-4">
      <span className="min-w-0 font-extrabold text-ink">
        <span className="block truncate">{name}</span>
        <span title={a.email} className="block truncate text-sm font-semibold text-ink-secondary">{a.email}</span>
      </span>
      <span className="font-semibold text-ink-secondary">{a.roles.join(', ')}</span>
      <span className={`w-fit rounded-full px-2.5 py-1 text-[13px] font-extrabold ${locked ? 'bg-danger-bg text-danger-fg' : 'bg-success-bg text-success-fg'}`}>{STATUS[a.status]}</span>
      {/* Không khóa chính mình: backend cũng chặn (409 self_lock). */}
      {!self && (
        <Link
          to={`/quan-tri/tai-khoan/${a.id}/${locked ? 'mo-khoa' : 'khoa'}`}
          state={{ account: a }}
          aria-label={`${locked ? 'Mở khóa' : 'Khóa'} ${name}`}
          className="min-h-11 py-2.5 font-extrabold text-brand-strong underline md:py-0"
        >
          {locked ? 'Mở khóa' : 'Khóa'}
        </Link>
      )}
    </li>
  )
}
