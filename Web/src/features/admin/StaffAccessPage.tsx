import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useParams } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { Button, Card, DataTable, Field, PageHeader, Select, Status } from '../../components/staff'
import { rbacWrites, useRbacWrite, usePermissionCatalog, useRoles, useUserAccess, type UserAccess } from './api'
import { labelCls, ReasonCard } from './staffFields'
import { isLastAdmin, LastAdminBlock, Loading, reasonSchema, RetryError, WriteError } from './ui'

const fmtExpiry = (iso: string | null) => (iso ? new Date(iso).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' }) : 'Không hết hạn')
// Hết hạn cuối ngày theo giờ máy người dùng.
const endOfDay = (date: string) => (date ? new Date(`${date}T23:59:59`).toISOString() : null)

// FR-ADM-04: quyền theo nhân sự (Figma 482:16011): role, ngoại lệ GRANT/REVOKE có hạn, quyền hiệu lực. Một lý do dùng cho thao tác kế tiếp.
export function StaffAccessPage() {
  const { id = '' } = useParams()
  const q = useUserAccess(id)
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  return <AccessEditor access={q.data} />
}

function AccessEditor({ access }: { access: UserAccess }) {
  const roles = useRoles()
  const catalog = usePermissionCatalog()
  const write = useRbacWrite()
  const form = useForm({ resolver: zodResolver(reasonSchema), defaultValues: { reason: '' } })
  const [roleCode, setRoleCode] = useState('')
  const [permission, setPermission] = useState('')
  const [effect, setEffect] = useState<'GRANT' | 'REVOKE'>('GRANT')
  const [date, setDate] = useState('')

  // Mọi thao tác đều qua kiểm tra lý do bắt buộc trước khi gửi.
  const act = (call: (reason: string) => Promise<unknown>) => () =>
    void form.handleSubmit(({ reason }) => write.mutate({ reason, call }, { onSuccess: () => form.reset() }))()

  const userId = access.userId
  const assignable = roles.data?.filter((r) => !access.roles.includes(r.code)) ?? []
  const roleName = (code: string) => roles.data?.find((r) => r.code === code)?.name ?? code
  // Không cho tự gỡ vai trò mang quyền quản lý phân quyền của chính mình; máy chủ cũng chặn (self_lockout).
  const isSelf = useAuth().user?.id === userId
  const keepsRbac = (code: string) => isSelf && !!roles.data?.find((r) => r.code === code)?.permissions.includes('rbac.manage')

  if (isLastAdmin(write.error)) return <LastAdminBlock onBack={write.reset} />
  return (
    <div className="flex flex-col gap-4">
      <PageHeader
        breadcrumb={[{ label: 'Nhân sự', to: '/quan-tri/nhan-su' }, { label: 'Phân quyền' }]}
        title="Quyền của nhân sự"
        subtitle="Quyền hiệu lực được tính từ vai trò và các ngoại lệ cá nhân."
        status={<span role="status">{write.isSuccess && <Status tone="success">Đã lưu quyền.</Status>}</span>}
      />
      {write.isError && <WriteError error={write.error} />}
      <div className="grid gap-4 lg:grid-cols-2">
        <Card title="Vai trò được gán">
          <div className="flex flex-col gap-3">
            {access.roles.length === 0 && <p className="text-[13px] text-ink-secondary">Chưa có vai trò nào.</p>}
            <ul>
              {access.roles.map((code) => (
                <li key={code} className="flex min-h-10 items-center justify-between gap-3 border-t border-line first:border-t-0">
                  <span className="text-[13px] font-bold text-ink">{roleName(code)}</span>
                  {keepsRbac(code) ? (
                    <span className="text-[12px] text-ink-secondary">Không tự gỡ được</span>
                  ) : (
                    <Button onClick={act((r) => rbacWrites.removeRole(userId, code, r))} aria-label={`Gỡ vai trò ${roleName(code)}`}>
                      Gỡ
                    </Button>
                  )}
                </li>
              ))}
            </ul>
            <div className="flex flex-wrap items-end gap-2">
              <div className="flex min-w-48 flex-1 flex-col gap-1.5">
                <label htmlFor="assign-role" className={labelCls}>
                  Gán thêm vai trò
                </label>
                <Select id="assign-role" value={roleCode} onChange={(e) => setRoleCode(e.target.value)}>
                  <option value="">Chọn vai trò</option>
                  {assignable.map((r) => (
                    <option key={r.id} value={r.code}>
                      {r.name}
                    </option>
                  ))}
                </Select>
              </div>
              <Button disabled={!roleCode} onClick={act((r) => rbacWrites.assignRole(userId, roleCode, r))} aria-label="Gán vai trò">
                Gán
              </Button>
            </div>
          </div>
        </Card>

        <Card title="Ngoại lệ" flush>
          <DataTable
            bare
            caption="Ngoại lệ"
            rows={access.overrides}
            rowKey={(o) => o.permission}
            empty={<p className="px-4 py-3 text-[13px] text-ink-secondary">Chưa có ngoại lệ.</p>}
            columns={[
              { key: 'perm', header: 'Quyền', render: (o) => <span className="break-all">{o.permission}</span> },
              { key: 'effect', header: 'Hiệu lực', render: (o) => <Status tone={o.effect === 'GRANT' ? 'success' : 'danger'}>{o.effect}</Status> },
              { key: 'exp', header: 'Hết hạn', render: (o) => fmtExpiry(o.expiresAt) },
              {
                key: 'rm',
                header: 'Thao tác',
                render: (o) => (
                  <Button onClick={act((r) => rbacWrites.removeOverride(userId, o.permission, r))} aria-label={`Gỡ ngoại lệ ${o.permission}`}>
                    Gỡ
                  </Button>
                ),
              },
            ]}
          />
        </Card>

        <Card
          title="Chỉnh ngoại lệ"
          action={
            <Button disabled={!permission} onClick={act((r) => rbacWrites.setOverride(userId, permission, effect, endOfDay(date), r))}>
              Đặt ngoại lệ
            </Button>
          }
        >
          <div className="grid gap-3 sm:grid-cols-3">
            <div className="flex flex-col gap-1.5">
              <label htmlFor="ov-permission" className={labelCls}>
                Quyền
              </label>
              <Select id="ov-permission" value={permission} onChange={(e) => setPermission(e.target.value)}>
                <option value="">Chọn quyền</option>
                {catalog.data?.map((p) => (
                  <option key={p.code} value={p.code}>
                    {p.code}
                  </option>
                ))}
              </Select>
            </div>
            <div className="flex flex-col gap-1.5">
              <label htmlFor="ov-effect" className={labelCls}>
                Hiệu lực
              </label>
              <Select id="ov-effect" value={effect} onChange={(e) => setEffect(e.target.value as 'GRANT' | 'REVOKE')}>
                <option value="GRANT">GRANT</option>
                <option value="REVOKE">REVOKE</option>
              </Select>
            </div>
            <div className="flex flex-col gap-1.5">
              <label htmlFor="ov-date" className={labelCls}>
                Ngày hết hạn (tùy chọn)
              </label>
              <Field id="ov-date" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
            </div>
          </div>
        </Card>

        <ReasonCard reg={form.register('reason')} error={form.formState.errors.reason} />
      </div>

      <Card title="Quyền hiệu lực">
        <p className="mb-2 text-xs text-ink-secondary">Hợp quyền từ vai trò, áp dụng REVOKE và GRANT theo ngoại lệ còn hiệu lực.</p>
        {access.effective.length === 0 ? (
          <p className="text-[13px] text-ink-secondary">Không có quyền nào.</p>
        ) : (
          <ul className="flex flex-wrap gap-2">
            {access.effective.map((p) => (
              <li key={p} className="rounded-full bg-muted px-2.5 py-1 text-xs font-bold text-ink">
                {p}
              </li>
            ))}
          </ul>
        )}
      </Card>
      <p className="text-xs text-ink-muted">Nhập lý do rồi bấm thao tác muốn thực hiện ở trên; lý do được ghi cho thao tác đó.</p>
    </div>
  )
}
