import { useState } from 'react'
import { useAuth } from '../../auth/AuthContext'
import { Button, DataTable, FilterBar, IconAction, PageHeader, Pager, SearchInput, Select, staffIcon, Status, useListParams } from '../../components/staff'
import { EmptyState, LoadingState } from '../../components/states'
import { AccountEditDialog } from './AccountEditDialog'
import { isStaffAccount, useAccounts, type Account, type AccountKind } from './accountsApi'
import { useMyPermissions, useRoles } from './api'
import { PasswordResetDialog } from './PasswordResetDialog'
import { StaffAccessDialog } from './StaffAccessDialog'
import { StaffCreateDialog } from './StaffCreateDialog'
import { RetryError } from './ui'

const STATUS = { ACTIVE: 'Hoạt động', LOCKED: 'Đã khóa', DELETED: 'Đã xóa' }
const TONE = { ACTIVE: 'success', LOCKED: 'danger', DELETED: 'neutral' } as const
const KINDS: [AccountKind, string][] = [['', 'Tất cả'], ['STAFF', 'Nhân sự'], ['STUDENT', 'Học viên']]

type RowAction = 'edit' | 'access' | 'password'
type Dialog = { kind: 'create' } | { kind: RowAction; account: Account }

// FR-ADM-07, FR-ADM-04, D-235: một màn cho mọi tài khoản. user.lock: xem, sửa, đặt lại mật khẩu, khóa; rbac.manage: tạo và phân quyền nhân sự.
export function AccountsPage() {
  const { user } = useAuth()
  const f = useListParams({ q: '', kind: '', role: '', status: '' })
  const perms = useMyPermissions().data
  const canAccount = !!perms?.has('user.lock')
  const canRbac = !!perms?.has('rbac.manage')
  // Chỉ có rbac.manage thì chỉ xem được nhân sự, như trước khi gộp màn.
  const kind = canAccount ? (f.params.kind as AccountKind) : 'STAFF'
  const roles = useRoles() // 403 với người không có rbac.manage: ô lọc vai trò chỉ còn nhãn
  // Vai trò đang lọc không thuộc tab đang mở thì bỏ qua, nếu không danh sách luôn rỗng.
  const role = kind === 'STUDENT' || (kind === 'STAFF' && f.params.role === 'STUDENT') ? '' : f.params.role
  const list = useAccounts({ ...f.params, kind, role }, f.page, !canAccount)
  const [dialog, setDialog] = useState<Dialog | null>(null)
  const [saved, setSaved] = useState('')
  const open = (d: Dialog) => {
    setSaved('')
    setDialog(d)
  }
  const close = () => setDialog(null)
  const roleName = (code: string) => roles.data?.find((r) => r.code === code)?.name ?? code
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        title="Quản lý tài khoản"
        subtitle="Sửa thông tin, phân quyền, đặt lại mật khẩu, khóa hoặc mở khóa tài khoản."
        actions={
          canRbac && (
            <Button variant="primary" icon={staffIcon.plus} onClick={() => open({ kind: 'create' })}>
              Tạo nhân sự
            </Button>
          )
        }
      />
      <FilterBar>
        {canAccount && (
          <div role="group" aria-label="Loại tài khoản" className="inline-flex rounded-[8px] border border-line bg-surface p-0.5">
            {KINDS.map(([v, label]) => (
              <button
                key={v}
                type="button"
                aria-pressed={kind === v}
                onClick={() => f.set('kind', v)}
                className={`min-h-11 rounded-[6px] px-3 text-[14px] font-bold focus-visible:outline-2 focus-visible:outline-brand md:min-h-8 ${kind === v ? 'bg-brand-strong text-white' : 'text-ink-secondary hover:bg-page'}`}
              >
                {label}
              </button>
            ))}
          </div>
        )}
        <SearchInput aria-label="Tên, tên đăng nhập hoặc email" value={f.text} onChange={(e) => f.setText(e.target.value)} placeholder="Tên, tên đăng nhập hoặc email" className="w-full md:w-[260px]" />
        {kind !== 'STUDENT' && (
          <Select aria-label="Vai trò" value={role} onChange={(e) => f.set('role', e.target.value)} className="w-full md:w-48">
            <option value="">Vai trò</option>
            {roles.data
              ?.filter((r) => kind !== 'STAFF' || r.code !== 'STUDENT')
              .map((r) => (
                <option key={r.id} value={r.code}>
                  {r.name}
                </option>
              ))}
          </Select>
        )}
        {canAccount && (
          <Select aria-label="Trạng thái" value={f.params.status} onChange={(e) => f.set('status', e.target.value)} className="w-full md:w-44">
            <option value="">Trạng thái</option>
            <option value="ACTIVE">{STATUS.ACTIVE}</option>
            <option value="LOCKED">{STATUS.LOCKED}</option>
            <option value="DELETED">{STATUS.DELETED}</option>
          </Select>
        )}
      </FilterBar>
      {saved && (
        <p role="status" className="font-bold text-success-fg">
          Đã lưu thông tin của {saved}.
        </p>
      )}
      {list.isPending ? (
        <LoadingState />
      ) : list.isError ? (
        <RetryError error={list.error} onRetry={() => list.refetch()} />
      ) : (
        <DataTable
          caption="Danh sách tài khoản"
          rows={list.data.data}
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
            { key: 'roles', header: 'Vai trò', render: (a) => a.roles.map(roleName).join(', ') },
            {
              key: 'status',
              header: 'Trạng thái',
              width: 'w-36',
              render: (a) => <Status tone={TONE[a.status]}>{STATUS[a.status]}</Status>,
            },
            {
              key: 'action',
              header: 'Thao tác',
              width: 'md:w-52',
              render: (a) => <RowActions a={a} self={a.id === user?.id} canAccount={canAccount} canRbac={canRbac} onOpen={(k) => open({ kind: k, account: a })} />,
            },
          ]}
        />
      )}
      <Pager page={f.page} total={list.data?.total} busy={list.isPlaceholderData} onPage={f.setPage} />
      {dialog?.kind === 'create' && <StaffCreateDialog onClose={close} />}
      {dialog?.kind === 'edit' && (
        <AccountEditDialog
          account={dialog.account}
          onClose={close}
          onSaved={(name) => {
            close()
            setSaved(name)
          }}
        />
      )}
      {dialog?.kind === 'access' && <StaffAccessDialog staff={dialog.account} onClose={close} />}
      {dialog?.kind === 'password' && <PasswordResetDialog account={dialog.account} onClose={close} />}
    </div>
  )
}

// Máy chủ kiểm lại mọi điều kiện: không sửa, khóa chính mình (409); sửa nhân sự cần thêm rbac.manage (403).
function RowActions({ a, self, canAccount, canRbac, onOpen }: { a: Account; self: boolean; canAccount: boolean; canRbac: boolean; onOpen: (k: RowAction) => void }) {
  if (a.status === 'DELETED') return null
  const name = a.displayName || a.username
  const locked = a.status === 'LOCKED'
  const staff = isStaffAccount(a)
  const canEdit = canAccount && !self && (!staff || canRbac)
  return (
    <span className="flex flex-wrap items-center justify-end gap-2 md:justify-start">
      {canEdit && <IconAction icon={staffIcon.edit} label="Sửa" aria-label={`Sửa ${name}`} onClick={() => onOpen('edit')} />}
      {staff && canRbac && <IconAction icon={staffIcon.shield} label="Phân quyền" aria-label={`Phân quyền ${name}`} onClick={() => onOpen('access')} />}
      {canEdit && !locked && <IconAction icon={staffIcon.key} label="Đặt lại mật khẩu" aria-label={`Đặt lại mật khẩu ${name}`} onClick={() => onOpen('password')} />}
      {canAccount && !self && (
        <IconAction
          icon={locked ? staffIcon.unlock : staffIcon.lock}
          label={locked ? 'Mở khóa' : 'Khóa'}
          aria-label={`${locked ? 'Mở khóa' : 'Khóa'} ${name}`}
          variant={locked ? 'secondary' : 'danger'}
          to={`/quan-tri/tai-khoan/${a.id}/${locked ? 'mo-khoa' : 'khoa'}`}
          state={{ account: a }}
        />
      )}
    </span>
  )
}
